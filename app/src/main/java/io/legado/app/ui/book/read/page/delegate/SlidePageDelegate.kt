package io.legado.app.ui.book.read.page.delegate

import android.graphics.Canvas
import androidx.core.graphics.withTranslation
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.entities.PageDirection

class SlidePageDelegate(readView: ReadView) : HorizontalPageDelegate(readView) {
    override val fluidTouch: Boolean get() = true

    override fun canSkipChildrenDraw(): Boolean {
        if (!isRunning || mDirection == PageDirection.NONE) return false
        val offsetX = touchX - startX
        return if (mDirection == PageDirection.NEXT) offsetX <= 0f else offsetX >= 0f
    }

    override fun onAnimStart(animationSpeed: Int) {
        if (fluidTouch) {
            startFluidAnim(animationSpeed, 0.9f)
            return
        }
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
        startScroll(touchX.toInt(), 0, distanceX.toInt(), 0, animationSpeed)
    }

    override fun onDraw(canvas: Canvas) {
        val offsetX = touchX - startX

        if ((mDirection == PageDirection.NEXT && offsetX > 0)
            || (mDirection == PageDirection.PREV && offsetX < 0)
        ) return
        val distanceX = if (offsetX > 0) offsetX - viewWidth else offsetX + viewWidth
        if (!isRunning) return
        if (mDirection == PageDirection.PREV) {
            canvas.withTranslation(distanceX + viewWidth) {
                curRecorder.draw(this)
            }
            canvas.withTranslation(distanceX) {
                prevRecorder.draw(this)
            }
        } else if (mDirection == PageDirection.NEXT) {
            canvas.withTranslation(distanceX) {
                nextRecorder.draw(this)
            }
            canvas.withTranslation(distanceX - viewWidth) {
                curRecorder.draw(this)
            }
        }
    }

    override fun onAnimStop() {
        if (!isCancel) {
            readView.fillPage(mDirection)
        }
    }
}