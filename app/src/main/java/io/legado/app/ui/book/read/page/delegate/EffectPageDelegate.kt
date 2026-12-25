package io.legado.app.ui.book.read.page.delegate

import android.graphics.Bitmap
import android.graphics.Canvas
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.effect.BitmapPageEffect
import io.legado.app.ui.book.read.page.effect.GpuShaderRenderer
import io.legado.app.ui.book.read.page.effect.PageEffect
import io.legado.app.ui.book.read.page.effect.PageEffects
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.utils.screenshot

/**
 * 翻页特效代理（Max 版）。
 *
 * 手势直接复用 [HorizontalPageDelegate] 的新跟手/惯性逻辑：
 * - 方向一确定就把当前页和目标页直接渲染成 GPU 就绪位图（自带 prepareToDraw），
 *   避免第一帧 onDraw 里才临时软件截图造成的卡顿；
 * - 安卓 13 以下或着色器失败时自动回退到纯 Canvas 绘制。
 */
class EffectPageDelegate(readView: ReadView) : HorizontalPageDelegate(readView) {

    override val fluidTouch: Boolean get() = true

    override val useCanvasRecorders: Boolean get() = false

    override fun canSkipChildrenDraw(): Boolean = isRunning

    private var effect: PageEffect = PageEffects.of(ReadBookConfig.pageEffect)
    private var gpuEffect: BitmapPageEffect? = asGpuEffect(effect)

    private var pageBitmap: Bitmap? = null
    private var otherBitmap: Bitmap? = null
    private var recordersReady = false

    private val bottomFrame = PageEffect.Frame { canvas ->
        curRecorder.draw(canvas)
    }

    private val topFrame = PageEffect.Frame { canvas ->
        val recorder = if (mDirection == PageDirection.PREV) prevRecorder else nextRecorder
        recorder.draw(canvas)
    }

    private fun asGpuEffect(e: PageEffect): BitmapPageEffect? =
        if (GpuShaderRenderer.isSupported()) e as? BitmapPageEffect else null

    override fun setDirection(direction: PageDirection) {
        // 不走基类 setBitmap()，避免把两页重复录进 CanvasRecorder 再拷一遍
        mDirection = direction
        prepareFrames()
    }

    fun refreshEffect() {
        recycleBitmaps()
        effect = PageEffects.of(ReadBookConfig.pageEffect)
        gpuEffect = asGpuEffect(effect)
        recordersReady = false
        readView.invalidate()
    }

    private fun prepareFrames() {
        val gpu = gpuEffect
        if (gpu != null && viewWidth > 0 && viewHeight > 0) {
            try {
                // 位图像素要重画，先解掉渲染器持有的旧 BitmapShader 纹理引用
                gpu.release()
                if (pageBitmap == null || pageBitmap?.width != viewWidth || pageBitmap?.height != viewHeight) {
                    recycleBitmaps()
                    pageBitmap = Bitmap.createBitmap(viewWidth, viewHeight, Bitmap.Config.ARGB_8888)
                    otherBitmap = Bitmap.createBitmap(viewWidth, viewHeight, Bitmap.Config.ARGB_8888)
                }
                pageBitmap = curPage.screenshot(pageBitmap, null)
                val targetPage = if (mDirection == PageDirection.PREV) prevPage else nextPage
                otherBitmap = targetPage.screenshot(otherBitmap, null)
                recordersReady = false
                return
            } catch (e: Throwable) {
                recycleBitmaps()
            }
        }
        // Canvas 路径：录进 recorder
        super.setBitmap()
        recordersReady = true
    }

    override fun onAnimStart(animationSpeed: Int) {
        val pace = if (ReadBookConfig.pageEffectCustomDuration) {
            ReadBookConfig.pageEffectDuration.coerceIn(0.3f, 2.5f)
        } else {
            DEFAULT_PACE
        }
        startFluidAnim(animationSpeed, pace)
    }

    override fun onDraw(canvas: Canvas) {
        if (mDirection == PageDirection.NONE || !isRunning) return
        val progress = fluidProgress()
        val forward = mDirection == PageDirection.NEXT
        val gpu = gpuEffect
        val old = pageBitmap
        val new = otherBitmap
        if (gpu != null && old != null && new != null && !old.isRecycled && !new.isRecycled) {
            if (gpu.drawWithBitmaps(canvas, progress, forward, old, new, ReadBookConfig.pageEffectColor)) {
                return
            }
        }
        if (!recordersReady) {
            super.setBitmap()
            recordersReady = true
        }
        effect.draw(canvas, progress, forward, viewWidth, viewHeight, bottomFrame, topFrame)
        // 非 GPU 回退路径下，五颜六色模式叠一层流动的彩虹柔光，保证老设备也有彩色过渡
        if (ReadBookConfig.pageEffectColor == PageEffects.RAINBOW_COLOR && progress in 0.001f..0.999f) {
            val w = viewWidth.toFloat()
            val h = viewHeight.toFloat()
            if (rainbowPaint.shader == null) {
                rainbowPaint.shader = android.graphics.LinearGradient(
                    0f, 0f, w * 0.8f, h * 0.8f,
                    intArrayOf(
                        0x99FF1744.toInt(), 0x99FFEA00.toInt(), 0x9929B6F6.toInt(),
                        0x997C4DFF.toInt(), 0x99FF1744.toInt()
                    ), null, android.graphics.Shader.TileMode.REPEAT
                )
            }
            val matrix = android.graphics.Matrix().apply {
                setTranslate(progress * w * 0.6f, (1f - progress) * h * 0.3f)
            }
            rainbowPaint.shader?.setLocalMatrix(matrix)
            canvas.drawRect(0f, 0f, w, h, rainbowPaint)
        }
    }

    override fun onAnimStop() {
        if (!isCancel) {
            readView.fillPage(mDirection)
        }
    }

    private fun recycleBitmaps() {
        gpuEffect?.release()
        pageBitmap?.let { if (!it.isRecycled) it.recycle() }
        otherBitmap?.let { if (!it.isRecycled) it.recycle() }
        pageBitmap = null
        otherBitmap = null
    }

    override fun onDestroy() {
        recycleBitmaps()
        super.onDestroy()
    }

    private val rainbowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        alpha = 90
    }

    private companion object {
        /** 不开自定义时长时默认比系统速度略轻快一些，减少拖沓感 */
        const val DEFAULT_PACE = 0.85f
    }
}
