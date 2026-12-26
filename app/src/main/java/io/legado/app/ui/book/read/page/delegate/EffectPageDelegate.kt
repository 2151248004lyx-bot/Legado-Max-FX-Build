package io.legado.app.ui.book.read.page.delegate

import android.graphics.Bitmap
import android.graphics.Canvas
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.effect.BitmapPageEffect
import io.legado.app.ui.book.read.page.effect.GpuPageEffect
import io.legado.app.ui.book.read.page.effect.GpuShaderRenderer
import io.legado.app.ui.book.read.page.effect.PageEffect
import io.legado.app.ui.book.read.page.effect.PageEffects
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.utils.screenshot
import kotlin.math.sin

/**
 * 翻页特效代理（Max 版）。
 * 手势完全沿用 HorizontalPageDelegate 原版判定，不做额外灵敏度放宽；
 * 着色器在全局缓存中只编译一次，翻页/换色不重新编译，切颜色不重载页面。
 */
class EffectPageDelegate(readView: ReadView) : HorizontalPageDelegate(readView) {

    private var effectIndex: Int = ReadBookConfig.pageEffect
    private var effect: PageEffect = PageEffects.of(effectIndex)
    private var gpuEffect: BitmapPageEffect? = asGpuEffect(effect)

    private var pageBitmap: Bitmap? = null
    private var otherBitmap: Bitmap? = null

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
        super.setDirection(direction)
        prepareGpuBitmaps()
    }

    /** 特效编号或颜色变化：只刷新绘制参数，不重新加载书籍页面；只有编号变化才换绘制器 */
    fun refreshEffect() {
        val newIdx = ReadBookConfig.pageEffect
        if (newIdx != effectIndex) {
            effectIndex = newIdx
            effect = PageEffects.of(effectIndex)
            gpuEffect = asGpuEffect(effect)
            if (isRunning || isMoved) prepareGpuBitmaps()
        }
        readView.invalidate()
    }

    private fun prepareGpuBitmaps() {
        if (!GpuShaderRenderer.isSupported() || viewWidth <= 0 || viewHeight <= 0) return
        try {
            if (pageBitmap == null || pageBitmap?.width != viewWidth || pageBitmap?.height != viewHeight || pageBitmap?.isRecycled == true) {
                recycleBitmaps()
                pageBitmap = Bitmap.createBitmap(viewWidth, viewHeight, Bitmap.Config.ARGB_8888)
                otherBitmap = Bitmap.createBitmap(viewWidth, viewHeight, Bitmap.Config.ARGB_8888)
            }
            pageBitmap = curPage.screenshot(pageBitmap, null)
            val targetPage = if (mDirection == PageDirection.PREV) prevPage else nextPage
            otherBitmap = targetPage.screenshot(otherBitmap, null)
            (gpuEffect as? GpuPageEffect)?.invalidateTextures()
        } catch (_: Throwable) {
        }
    }

    private fun currentProgress(): Float {
        val w = viewWidth.coerceAtLeast(1).toFloat()
        val offsetX = touchX - startX
        val d = if (mDirection == PageDirection.PREV) offsetX else -offsetX
        return (d / w).coerceIn(0f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        if (mDirection == PageDirection.NONE || !isRunning) return
        val progress = currentProgress()
        val forward = mDirection == PageDirection.NEXT
        val color = ReadBookConfig.pageEffectColor
        val gpu = gpuEffect
        val old = pageBitmap
        val new = otherBitmap
        var drawnGpu = false
        if (gpu != null && old != null && new != null && !old.isRecycled && !new.isRecycled) {
            try {
                drawnGpu = gpu.drawWithBitmaps(canvas, progress, forward, old, new, color)
            } catch (_: Throwable) {
                drawnGpu = false
            }
        }
        if (!drawnGpu) {
            effect.draw(canvas, progress, forward, viewWidth, viewHeight, bottomFrame, topFrame)
            // 非 GPU 回退路径下也画颜色过渡：彩虹球画彩虹柔光，普通色球画所选颜色柔光，颜色必选得中、看得见
            if (progress in 0.001f..0.999f) {
                drawColorTintOverlay(canvas, progress, color)
            }
        }
    }

    private fun drawColorTintOverlay(canvas: Canvas, progress: Float, color: Int) {
        val w = viewWidth.toFloat()
        val h = viewHeight.toFloat()
        val envelope = sin(progress * Math.PI).toFloat()
        if (color == PageEffects.RAINBOW_COLOR) {
            if (rainbowPaint.shader == null) {
                rainbowPaint.shader = android.graphics.LinearGradient(
                    0f, 0f, w * 0.85f, h * 0.85f,
                    intArrayOf(
                        0x80FF1744.toInt(), 0x80FFEA00.toInt(), 0x8029B6F6.toInt(),
                        0x807C4DFF.toInt(), 0x80FF1744.toInt()
                    ), null, android.graphics.Shader.TileMode.REPEAT
                )
            }
            val matrix = android.graphics.Matrix().apply {
                setTranslate(progress * w * 0.6f, (1f - progress) * h * 0.3f)
            }
            rainbowPaint.shader?.setLocalMatrix(matrix)
            rainbowPaint.alpha = (150 * envelope).toInt().coerceIn(0, 255)
            canvas.drawRect(0f, 0f, w, h, rainbowPaint)
        } else {
            // 普通色球：画一道带所选颜色的边缘过渡光带，不会把正文盖死但颜色一眼可见
            val edgePaint = tintPaint
            val positions = floatArrayOf(0f, 0.5f, 1f)
            val a = (90 * envelope).toInt().coerceIn(0, 255)
            val c = android.graphics.Color.argb(a, android.graphics.Color.red(color), android.graphics.Color.green(color), android.graphics.Color.blue(color))
            val c0 = android.graphics.Color.argb(0, android.graphics.Color.red(color), android.graphics.Color.green(color), android.graphics.Color.blue(color))
            edgePaint.shader = android.graphics.LinearGradient(
                0f, 0f, w * (0.3f + 0.6f * progress), h * (0.3f + 0.6f * progress),
                intArrayOf(c0, c, c0), positions, android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, edgePaint)
        }
    }

    private val tintPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val rainbowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    override fun onAnimStart(animationSpeed: Int) {
        val distanceX: Float
        when (mDirection) {
            PageDirection.NEXT -> distanceX =
                if (isCancel) {
                    var dis = viewWidth - startX + touchX
                    if (dis > viewWidth) {
                        dis = viewWidth.toFloat()
                    }
                    viewWidth - dis
                } else {
                    -(touchX + (viewWidth - startX))
                }

            else -> distanceX =
                if (isCancel) {
                    -(touchX - startX)
                } else {
                    viewWidth - (touchX - startX)
                }
        }
        val speed = if (ReadBookConfig.pageEffectCustomDuration) {
            (ReadBookConfig.pageEffectDuration.coerceIn(0.3f, 2.5f) * animationSpeed).toInt()
        } else {
            animationSpeed
        }
        startScroll(touchX.toInt(), 0, distanceX.toInt(), 0, speed)
    }

    override fun onAnimStop() {
        if (!isCancel) {
            readView.fillPage(mDirection)
        }
    }

    private fun recycleBitmaps() {
        pageBitmap?.let { if (!it.isRecycled) it.recycle() }
        otherBitmap?.let { if (!it.isRecycled) it.recycle() }
        pageBitmap = null
        otherBitmap = null
    }

    override fun onDestroy() {
        gpuEffect?.release()
        recycleBitmaps()
        super.onDestroy()
    }
}
