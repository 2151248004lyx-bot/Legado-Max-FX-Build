package io.legado.app.ui.book.read.page.effect

/*
 * 参考代码来源说明
 *
 * 本文件里的 GpuShaders.INK / SOFT_WIPE / CLOUD 三条 AGSL 公式移植自
 * ch6vip/novel-sound（中文名「什锦铺」）的 assets/shaders/reader_ink_dissolve.frag、
 * reader_soft_wipe.frag、reader_cloud_dissolve.frag，该项目与本项目同为 GPL-3.0，
 * 按同一协议做了 Kotlin/AGSL 改写；GpuMaskShaders.kt 中其余着色器为本项目自行编写。
 */
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build

/** 能用两张页面位图走 GPU 的特效。 */
interface BitmapPageEffect {

    /** 丢掉抓着页面位图的纹理缓存。换特效或退出阅读时调用。 */
    fun release() = Unit

    fun drawWithBitmaps(
        canvas: Canvas,
        progress: Float,
        forward: Boolean,
        old: Bitmap,
        new: Bitmap,
        color: Int
    ): Boolean
}

/**
 * 在 [fallback]（纯 Canvas 实现）之外，追加一条 AGSL 着色器通道。
 *
 * 系统 ≥ 13（API 33）时用 GPU 单遍着色器；否则或无位图时回退到 [fallback]，
 * 保证老设备上依然可用。
 */
class GpuPageEffect(
    private val fallback: PageEffect,
    private val agsl: String,
    private val scale: Float = 1.2f
) : PageEffect, BitmapPageEffect {

    override val name: String get() = fallback.name

    override val durationScale: Float get() = scale

    private val baseKey get() = "fx_base:" + agsl
    private val rainbowKey get() = "fx_rainbow:" + agsl
    private val rainbowCode by lazy { buildRainbowAgsl(agsl) }

    override fun release() {
        // 只释放位图贴图引用，编译好的 RuntimeShader 留在全局缓存里，下次翻页/切换直接复用，绝不重新编译
        (getCached(baseKey) as? GpuShaderRenderer)?.invalidateTextures()
        (getCached(rainbowKey) as? GpuShaderRenderer)?.invalidateTextures()
    }

    /** 页面位图重绘后调用：只失效贴图纹理缓存，保留已编译着色器 */
    fun invalidateTextures() {
        (getCached(baseKey) as? GpuShaderRenderer)?.invalidateTextures()
        (getCached(rainbowKey) as? GpuShaderRenderer)?.invalidateTextures()
    }

    override fun draw(
        canvas: Canvas,
        progress: Float,
        forward: Boolean,
        width: Int,
        height: Int,
        bottom: PageEffect.Frame,
        top: PageEffect.Frame
    ) = fallback.draw(canvas, progress, forward, width, height, bottom, top)

    override fun drawWithBitmaps(
        canvas: Canvas,
        progress: Float,
        forward: Boolean,
        old: Bitmap,
        new: Bitmap,
        color: Int
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val rainbow = color == PageEffects.RAINBOW_COLOR
        val key = if (rainbow) rainbowKey else baseKey
        return try {
            var r = getCached(key) as? GpuShaderRenderer
            if (r == null) {
                val code = if (rainbow) rainbowCode else agsl
                r = GpuShaderRenderer(code)
                putCached(key, r)
            }
            r.draw(canvas, progress, forward, old, new, if (rainbow) android.graphics.Color.WHITE else color)
            true
        } catch (e: Throwable) {
            // 只有当前这种配色（例如彩虹拼接异常）临时跳过本次 GPU 绘制，退回 Canvas 绘制；
            // 不销毁其他配色已编译好的着色器，也不永久锁死 GPU 通道
            false
        }
    }

    /** 后台线程预热编译该特效的普通色与彩虹色着色器，首次打开选择窗时调用 */
    fun prewarm() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        for ((key, code) in listOf(baseKey to agsl, rainbowKey to rainbowCode)) {
            if (getCached(key) == null) {
                try {
                    putCached(key, GpuShaderRenderer(code))
                } catch (_: Throwable) {
                }
            }
        }
    }

    companion object {
        private val rendererCache = HashMap<String, Any>()

        private fun getCached(key: String): Any? = synchronized(rendererCache) { rendererCache[key] }

        private fun putCached(key: String, value: Any) {
            synchronized(rendererCache) { rendererCache[key] = value }
        }

        fun prewarmAll(effects: List<PageEffect>) {
            effects.filterIsInstance<GpuPageEffect>().forEach { it.prewarm() }
        }
    }
}

object GpuShaders {

    /** 水墨消散 —— 移植自 reader_ink_dissolve.frag */
    val INK: String = """
        uniform float2 uSize;
        uniform float uProgress;
        uniform float uForward;
        uniform float uOriginY;
        uniform float4 uTint;
        uniform shader uOutgoing;
        uniform shader uIncoming;

        float hash(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float noise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), f.x),
                       mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0)), f.x), f.y);
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uSize;
            float x = mix(1.0 - uv.x, uv.x, uForward);
            float envelope = sin(uProgress * 3.14159265);
            float t = uProgress * 1.6;
            float ragged = noise(float2(uv.y * 13.0, t))
                         - noise(float2(uOriginY * 13.0, t));
            float d = x - (1.12 - 1.24 * uProgress) + ragged * 0.052 * envelope;
            float2 suv = clamp(uv, float2(0.001), float2(0.999)) * uSize;
            half4 oldInk = uOutgoing.eval(suv);
            half4 newInk = uIncoming.eval(suv);
            float reveal = smoothstep(-0.017, 0.017, d);
            float wet = exp(-d * d / 0.0015) * envelope;
            half4 outp = mix(oldInk, newInk, reveal);
            outp.rgb = mix(outp.rgb, uTint.rgb, half(wet * uTint.a));
            return outp;
        }
    """.trimIndent()

    /** 柔边扫过 —— 移植自 reader_soft_wipe.frag */
    val SOFT_WIPE: String = """
        uniform float2 uSize;
        uniform float uProgress;
        uniform float uForward;
        uniform float uOriginY;
        uniform float4 uTint;
        uniform shader uOutgoing;
        uniform shader uIncoming;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uSize;
            float x = mix(1.0 - uv.x, uv.x, uForward);
            float d = x - (1.12 - 1.24 * uProgress);
            float envelope = sin(uProgress * 3.14159265);
            float2 suv = clamp(uv, float2(0.001), float2(0.999)) * uSize;
            half4 oldPage = uOutgoing.eval(suv);
            half4 newPage = uIncoming.eval(suv);
            float reveal = smoothstep(-0.020, 0.020, d);
            half4 outp = mix(oldPage, newPage, reveal);
            float shadow = exp(-((d + 0.022) * (d + 0.022)) / 0.0010);
            float light = exp(-((d - 0.010) * (d - 0.010)) / 0.0009);
            outp.rgb *= half(1.0 - shadow * 0.035 * envelope);
            outp.rgb = mix(outp.rgb, uTint.rgb, half(light * 0.55 * uTint.a * (0.35 + envelope)));
            return outp;
        }
    """.trimIndent()

    /** 云雾消散 —— 移植自 reader_cloud_dissolve.frag */
    val CLOUD: String = """
        uniform float2 uSize;
        uniform float uProgress;
        uniform float uForward;
        uniform float uOriginY;
        uniform float4 uTint;
        uniform shader uOutgoing;
        uniform shader uIncoming;

        float hash(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float noise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            return mix(mix(hash(i), hash(i + float2(1.0, 0.0)), f.x),
                       mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0)), f.x), f.y);
        }

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / uSize;
            float x = mix(1.0 - uv.x, uv.x, uForward);
            float envelope = sin(uProgress * 3.14159265);
            float origin = 0.82 + (uOriginY - 0.82) * 0.35;
            float curvature = uSize.y / uSize.x * 0.55;
            float dist = length(float2(x - 1.12, (uv.y - origin) * curvature));
            float reach = length(float2(1.12, max(origin, 1.0 - origin) * curvature)) + 0.08;
            float d = mix(0.04, reach, uProgress) - dist;
            float lobes = noise(float2(uv.y * 9.0, uProgress * 1.2))
                        - noise(float2(uOriginY * 9.0, uProgress * 1.2));
            d += lobes * 0.095 * envelope;
            float2 suv = clamp(uv, float2(0.001), float2(0.999)) * uSize;
            half4 oldPage = uOutgoing.eval(suv);
            half4 newPage = uIncoming.eval(suv);
            float reveal = smoothstep(-0.030, 0.030, d);
            float fog = exp(-d * d / 0.0025) * envelope;
            half4 outp = mix(oldPage, newPage, reveal);
            outp.rgb = mix(outp.rgb, uTint.rgb, half(fog * uTint.a));
            float rim = exp(-((d + 0.030) * (d + 0.030)) / 0.0008);
            outp.rgb *= half(1.0 - rim * 0.045 * envelope);
            return outp;
        }
    """.trimIndent()
}

/**
 * 把着色器中的固定染色色值 uTint.rgb 替换为随屏幕位置与翻页进度流动的彩虹渐变色，
 * 其余遮罩公式与明暗阴影保持不变；保留 uTint uniform 供 alpha 通道继续使用。
 */
internal fun buildRainbowAgsl(src: String): String {
    if (!src.contains("half4 main(")) return src
    val fn = """
        half3 rainbowTint(float2 uv, float p) {
            float h = fract(uv.x * 1.15 + uv.y * 0.85 - p * 1.5);
            float r = clamp(abs(h * 6.0 - 3.0) - 1.0, 0.0, 1.0);
            float g = clamp(2.0 - abs(h * 6.0 - 2.0), 0.0, 1.0);
            float b = clamp(2.0 - abs(h * 6.0 - 4.0), 0.0, 1.0);
            return half3(half(r), half(g), half(b));
        }

    """.trimIndent() + "\n"
    var out = src.replace("uTint.rgb", "rainbowTint(fragCoord / uSize, uProgress)")
    out = out.replace("half4 main(", fn + "half4 main(")
    // 找到最后一个 return 语句，在返回前把结果颜色混入 85% 流动彩虹，保证任何特效公式都有明显彩色过渡
    val matches = Regex("return\\s+(\\w+)\\s*;").findAll(out).toList()
    if (matches.isNotEmpty()) {
        val m = matches.last()
        val varName = m.groupValues[1]
        val replacement = "$varName.rgb = mix($varName.rgb, rainbowTint(fragCoord / uSize, uProgress), 0.85);\n            return $varName;"
        out = out.substring(0, m.range.first) + replacement + out.substring(m.range.last + 1)
    }
    return out
}
