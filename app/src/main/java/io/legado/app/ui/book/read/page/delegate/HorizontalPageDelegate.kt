package io.legado.app.ui.book.read.page.delegate

import android.os.SystemClock
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.Scroller
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.utils.canvasrecorder.CanvasRecorderFactory
import io.legado.app.utils.screenshot
import kotlin.math.abs

abstract class HorizontalPageDelegate(readView: ReadView) : PageDelegate(readView) {

    protected var curRecorder = CanvasRecorderFactory.create()
    protected var prevRecorder = CanvasRecorderFactory.create()
    protected var nextRecorder = CanvasRecorderFactory.create()
    private val slopSquare get() = readView.pageSlopSquare2

    /** 开启新版跟手/惯性手感；默认 false 保持原逻辑，仿真与无动画不受影响 */
    protected open val fluidTouch: Boolean get() = false

    override val isFluidTouch: Boolean get() = fluidTouch

    private var velocityTracker: VelocityTracker? = null
    private var releaseVelocityX = 0f
    private var releaseVelocityY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastPointerX = 0f
    private var zeroTouchX = 0f
    private var grabFingerX = 0f
    private var grabTouchX = 0f
    private var isGrabbing = false
    private var boundaryBlocked = false
    private var gestureSeq = 0

    /** 是否走 CanvasRecorder 三录制器缓存（特效代理直接用位图，不重复预录） */
    protected open val useCanvasRecorders: Boolean get() = true
    private var preloadTask: Runnable? = null
    private var preloadedAt = 0L

    override fun setViewSize(width: Int, height: Int) {
        super.setViewSize(width, height)
        schedulePreload()
    }

    private fun isPreloadFresh(): Boolean {
        return preloadedAt > 0L && SystemClock.uptimeMillis() - preloadedAt < 800L
    }

    /** 手指空闲时提前录好当前/上一/下一页录制器，起手滑第一下不用临时现场录制 */
    fun schedulePreload() {
        if (!useCanvasRecorders) return
        preloadTask?.let { readView.removeCallbacks(it) }
        val task = Runnable {
            preloadTask = null
            if (isRunning || isMoved || viewWidth <= 0 || viewHeight <= 0) return@Runnable
            try {
                prevPage.screenshot(prevRecorder)
                nextPage.screenshot(nextRecorder)
                curPage.screenshot(curRecorder)
                preloadedAt = SystemClock.uptimeMillis()
            } catch (_: Throwable) {
                preloadedAt = 0L
            }
        }
        preloadTask = task
        readView.postDelayed(task, 120)
    }

    private fun cancelPreload() {
        preloadTask?.let { readView.removeCallbacks(it) }
        preloadTask = null
    }

    override fun setDirection(direction: PageDirection) {
        super.setDirection(direction)
        if (useCanvasRecorders && isPreloadFresh()) return
        setBitmap()
    }

    open fun setBitmap() {
        when (mDirection) {
            PageDirection.PREV -> {
                prevPage.screenshot(prevRecorder)
                curPage.screenshot(curRecorder)
            }

            PageDirection.NEXT -> {
                nextPage.screenshot(nextRecorder)
                curPage.screenshot(curRecorder)
            }

            else -> Unit
        }
    }

    fun upRecorder() {
        cancelPreload()
        preloadedAt = 0L
        curRecorder.recycle()
        prevRecorder.recycle()
        nextRecorder.recycle()
        curRecorder = CanvasRecorderFactory.create()
        prevRecorder = CanvasRecorderFactory.create()
        nextRecorder = CanvasRecorderFactory.create()
    }

    override fun onDown() {
        if (fluidTouch) {
            // 动画途中按下抓取页面时，保留方向和运行状态，不能把画面清回原页
            if (!isGrabbing) {
                isMoved = false
                noNext = false
                isRunning = false
                isCancel = false
                mDirection = PageDirection.NONE
            } else {
                readView.startX = zeroTouchX
            }
        } else {
            super.onDown()
        }
    }

    override fun onTouch(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) cancelPreload()
        if (fluidTouch) {
            fluidOnTouch(event)
        } else {
            legacyOnTouch(event)
        }
    }

    private fun legacyOnTouch(event: MotionEvent) {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                abortAnim()
            }

            MotionEvent.ACTION_MOVE -> {
                onScroll(event)
            }

            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                onAnimStart(readView.defaultAnimationSpeed)
            }
        }
    }

    private fun fluidOnTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureSeq++
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
                releaseVelocityX = 0f
                releaseVelocityY = 0f
                activePointerId = event.getPointerId(0)
                lastPointerX = event.x
                boundaryBlocked = false
                isCancel = false
                noNext = false
                // 动画进行中按下：直接抓住当前位置继续跟手，不闪回原页也不抢跑翻完
                if (isRunning && isStarted && mDirection != PageDirection.NONE && !scroller.isFinished) {
                    isGrabbing = true
                    grabFingerX = event.x
                    grabTouchX = touchX
                    zeroTouchX = startX
                    scroller.abortAnimation()
                    isMoved = true
                    isRunning = true
                    isStarted = true
                } else {
                    isGrabbing = false
                    isMoved = false
                    isRunning = false
                    isStarted = false
                    mDirection = PageDirection.NONE
                }
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val idx = event.findPointerIndex(activePointerId)
                val fx = if (idx >= 0) event.getX(idx) else event.x
                val fy = if (idx >= 0) event.getY(idx) else event.y
                when {
                    isGrabbing -> {
                        val nextX = grabTouchX + (fx - grabFingerX)
                        applyTouch(nextX, fy)
                        lastPointerX = fx
                    }

                    !isMoved -> {
                        val dx = fx - startX
                        val dy = fy - startY
                        if (abs(dx) >= horizontalSlop && abs(dx) >= abs(dy)) {
                            val dir = if (dx < 0) PageDirection.NEXT else PageDirection.PREV
                            if ((dir == PageDirection.PREV && !hasPrev()) || (dir == PageDirection.NEXT && !hasNext())) {
                                boundaryBlocked = true
                                lastPointerX = fx
                                return
                            }
                            setDirection(dir)
                            zeroTouchX = startX
                            isMoved = true
                            applyTouch(fx, fy)
                        }
                        lastPointerX = fx
                    }

                    else -> {
                        // 用增量累加，多指切换时画面位置也不跳
                        val step = fx - lastPointerX
                        lastPointerX = fx
                        applyTouch(touchX + step, fy)
                    }
                }
                if (isMoved) {
                    isCancel = fluidProgress() < FINISH_RATIO
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId && event.pointerCount > 1) {
                    val newIdx = if (event.actionIndex == 0) 1 else 0
                    activePointerId = event.getPointerId(newIdx)
                    lastPointerX = event.getX(newIdx)
                    grabFingerX = event.getX(newIdx)
                    grabTouchX = touchX
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val vt = velocityTracker
                velocityTracker = null
                if (vt != null) {
                    vt.addMovement(event)
                    vt.computeCurrentVelocity(1000)
                    releaseVelocityX = vt.xVelocity
                    releaseVelocityY = vt.yVelocity
                    vt.recycle()
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                isGrabbing = false
                if (isMoved && mDirection != PageDirection.NONE) {
                    isCancel = if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
                        true
                    } else {
                        val p = fluidProgress()
                        val withDir = if (mDirection == PageDirection.NEXT) {
                            releaseVelocityX < -MIN_FLING_VELOCITY
                        } else {
                            releaseVelocityX > MIN_FLING_VELOCITY
                        }
                        !(p >= FINISH_RATIO || (withDir && p > 0.015f))
                    }
                    onAnimStart(readView.defaultAnimationSpeed)
                } else {
                    // 极小位移的高速轻扫：手指没滑出多少距离但甩得快，直接翻
                    if (event.actionMasked == MotionEvent.ACTION_UP && !boundaryBlocked &&
                        abs(releaseVelocityX) >= MIN_FLING_VELOCITY && abs(releaseVelocityX) > abs(releaseVelocityY)
                    ) {
                        val dir = if (releaseVelocityX < 0f) PageDirection.NEXT else PageDirection.PREV
                        if ((dir == PageDirection.PREV && hasPrev()) || (dir == PageDirection.NEXT && hasNext())) {
                            isCancel = false
                            setDirection(dir)
                            zeroTouchX = startX
                            readView.startX = zeroTouchX
                            isMoved = true
                            applyTouch(startX, event.y)
                            onAnimStart(readView.defaultAnimationSpeed)
                            return
                        }
                    }
                    isRunning = false
                }
            }
        }
    }

    private fun applyTouch(x: Float, y: Float) {
        val a = if (mDirection == PageDirection.NEXT) zeroTouchX - viewWidth else zeroTouchX
        val b = if (mDirection == PageDirection.NEXT) zeroTouchX else zeroTouchX + viewWidth
        val clamped = x.coerceIn(minOf(a, b), maxOf(a, b))
        readView.startX = zeroTouchX
        readView.setTouchPoint(clamped, y, false)
        isRunning = true
        readView.postInvalidateOnAnimation()
    }

    /** 进度 0→1（0 为当前页，1 为目标页） */
    protected fun fluidProgress(): Float {
        val w = viewWidth.coerceAtLeast(1)
        val d = if (mDirection == PageDirection.NEXT) zeroTouchX - touchX else touchX - zeroTouchX
        return (d / w).coerceIn(0f, 1f)
    }

    /** 松手后带初速衔接的减速动画，避免机械匀速和速度断层 */
    protected fun startFluidAnim(animationSpeed: Int, paceScale: Float = 1f) {
        if (!isMoved) {
            zeroTouchX = startX
            readView.touchX = zeroTouchX
        }
        val target = if (isCancel) {
            zeroTouchX
        } else if (mDirection == PageDirection.NEXT) {
            zeroTouchX - viewWidth
        } else {
            zeroTouchX + viewWidth
        }
        val dx = (target - touchX).toInt()
        if (dx == 0 || viewWidth <= 0) {
            isStarted = false
            isMoved = false
            isRunning = false
            onAnimStop()
            readView.invalidate()
            return
        }
        val remaining = abs(dx).toFloat() / viewWidth
        val baseMs = animationSpeed.toFloat() * paceScale * remaining
        val speedFactor = (2400f / (abs(releaseVelocityX) + 1800f)).coerceIn(0.7f, 1.15f)
        val durationMs = (baseMs * speedFactor).toInt().coerceIn(95, 600)
        val interpolatorFactor = if (abs(releaseVelocityX) > 300f) {
            (abs(releaseVelocityX) * durationMs / 1000f / abs(dx)).coerceIn(1.0f, 2.6f)
        } else {
            1.45f
        }
        scroller = Scroller(context, DecelerateInterpolator(interpolatorFactor))
        scroller.startScroll(touchX.toInt(), touchY.toInt(), dx, 0, durationMs)
        isStarted = true
        isRunning = true
        readView.postInvalidateOnAnimation()
    }

    /** 传统手势松手方向判定，仿真代理覆写为按总进度比例判定 */
    protected open fun computeLegacyCancel(sumX: Float): Boolean {
        return if (mDirection == PageDirection.NEXT) sumX > lastX else sumX < lastX
    }

    private fun onScroll(event: MotionEvent) {
        val action: Int = event.action
        val pointerUp =
            action and MotionEvent.ACTION_MASK == MotionEvent.ACTION_POINTER_UP
        val skipIndex = if (pointerUp) event.actionIndex else -1
        // Determine focal point
        var sumX = 0f
        var sumY = 0f
        val count: Int = event.pointerCount
        for (i in 0 until count) {
            if (skipIndex == i) continue
            sumX += event.getX(i)
            sumY += event.getY(i)
        }
        val div = if (pointerUp) count - 1 else count
        val focusX = sumX / div
        val focusY = sumY / div
        //判断是否移动了
        if (!isMoved) {
            val deltaX = (focusX - startX).toInt()
            val deltaY = (focusY - startY).toInt()
            val distance = deltaX * deltaX + deltaY * deltaY
            isMoved = distance > slopSquare
            if (isMoved) {
                if (sumX - startX > 0) {
                    //如果上一页不存在
                    if (!hasPrev()) {
                        noNext = true
                        return
                    }
                    setDirection(PageDirection.PREV)
                } else {
                    //如果不存在表示没有下一页了
                    if (!hasNext()) {
                        noNext = true
                        return
                    }
                    setDirection(PageDirection.NEXT)
                }
                readView.setStartPoint(event.x, event.y, false)
            }
        }
        if (isMoved) {
            isCancel = computeLegacyCancel(sumX)
            isRunning = true
            //设置触摸点
            readView.setTouchPoint(sumX, sumY)
        }
    }

    override fun stopScroll() {
        if (fluidTouch) {
            isStarted = false
            val seq = gestureSeq
            readView.post {
                // 防止动画刚结束时紧接着按下的新手势被旧任务清掉
                if (seq == gestureSeq) {
                    isMoved = false
                    isRunning = false
                    readView.invalidate()
                    schedulePreload()
                }
            }
        } else {
            super.stopScroll()
            schedulePreload()
        }
    }

    override fun abortAnim() {
        if (fluidTouch) {
            isGrabbing = false
            isStarted = false
            isMoved = false
            isRunning = false
            scroller.abortAnimation()
            readView.isAbortAnim = false
        } else {
            isStarted = false
            isMoved = false
            isRunning = false
            if (!scroller.isFinished) {
                readView.isAbortAnim = true
                scroller.abortAnimation()
                readView.invalidate()
            } else {
                readView.isAbortAnim = false
            }
        }
    }

    override fun nextPageByAnim(animationSpeed: Int) {
        commitOngoingTurn()
        abortAnim()
        if (!hasNext()) return
        setDirection(PageDirection.NEXT)
        val y = when {
            startY > viewHeight / 2 -> viewHeight.toFloat() * 0.9f
            else -> 1f
        }
        readView.setStartPoint(viewWidth.toFloat() * 0.9f, y, false)
        onAnimStart(animationSpeed)
    }

    override fun prevPageByAnim(animationSpeed: Int) {
        commitOngoingTurn()
        abortAnim()
        if (!hasPrev()) return
        setDirection(PageDirection.PREV)
        readView.setStartPoint(0f, viewHeight.toFloat(), false)
        onAnimStart(animationSpeed)
    }

    /** 程序主动翻页前先结清未播完的正向动画，避免打断后丢页 */
    private fun commitOngoingTurn() {
        if (isStarted && isRunning && !isCancel && mDirection != PageDirection.NONE) {
            readView.fillPage(mDirection)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelPreload()
        velocityTracker?.recycle()
        velocityTracker = null
        prevRecorder.recycle()
        curRecorder.recycle()
        nextRecorder.recycle()
    }

    private val horizontalSlop: Int by lazy {
        (ViewConfiguration.get(context).scaledTouchSlop * 0.5f).toInt().coerceIn(8, 20)
    }

    private companion object {
        const val FINISH_RATIO = 0.32f
        const val MIN_FLING_VELOCITY = 850f
    }
}
