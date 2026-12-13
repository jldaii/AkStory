package com.custom.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.OverScroller
import com.custom.dp
import com.custom.getAvatar
import kotlin.math.max
import kotlin.math.min

class ScalableImageView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    /** 解码图片时的目标像素宽度。 */
    private val IMAGE_SIZE = 300.dp.toInt()

    /** 复用的抗锯齿画笔，避免每帧分配对象。 */
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** 根据显示尺寸预解码并复用的头像位图。 */
    private val bitmap = getAvatar(resources, IMAGE_SIZE)

    /** 未缩放图片居中时的横向偏移。 */
    private var originalOffsetX = 0f

    /** 未缩放图片居中时的纵向偏移。 */
    private var originalOffsetY = 0f

    /** 手势引起的额外水平位移，受位图边界限制。 */
    private var offsetX = 0f

    /** 手势引起的额外垂直位移，受位图边界限制。 */
    private var offsetY = 0f

    /** 完整显示图片需要的最小缩放比。 */
    private var smallScale = 0f

    /** 覆盖视口后进一步放大的最大缩放比。 */
    private var bigScale = 0f

    /** 当前是否已放大并允许拖动。 */
    var big = false

    /** 覆盖视口后允许的额外放大倍数。 */
    val EXTRA_SCALE_FACTOR = 1.5f

    /** 手势和动画共用的当前缩放比，变化后请求重绘。 */
    private var currentScale = 0f
        set(value) {
            field = value
            invalidate()
        }

    /** 驱动双击缩放，直接写入属性以避免反射。 */
    private val scaleAnimator = ValueAnimator.ofFloat(smallScale, bigScale).apply {
        addUpdateListener { currentScale = it.animatedValue as Float }
    }

    /** 惯性滑动期间按帧更新位置的任务。 */
    private var henFlingRunner = HenFlingRunner()

    /** 按抬手速度和上下界计算惯性位移。 */
    private val scroller = OverScroller(context)

    /** 处理拖动、双击和快速滑动的回调。 */
    private val henGestureListener = HenGestureListener()

    /** 双指缩放的焦点与比例处理器。 */
    private val scaleGestureListener = HenScaleGestureListener()

    /** 识别单指手势，双指缩放时暂停接收事件。 */
    private val gestureDetector = GestureDetector(context, henGestureListener)

    /** 优先识别多点输入和缩放焦点。 */
    private val scaleGestureDetector = ScaleGestureDetector(context, scaleGestureListener)

    /** 根据视口重算偏移、缩放边界和动画端点。 */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        originalOffsetX = (width - IMAGE_SIZE) / 2f
        originalOffsetY = (height - IMAGE_SIZE) / 2f

        if (bitmap.width / bitmap.height.toFloat() > width / height.toFloat()) {
            smallScale = width / bitmap.width.toFloat()
            bigScale = height / bitmap.height.toFloat() * EXTRA_SCALE_FACTOR
        } else {
            smallScale = height / bitmap.height.toFloat()
            bigScale = width / bitmap.width.toFloat() * EXTRA_SCALE_FACTOR
        }
        big = false
        currentScale = smallScale
        scaleAnimator.setFloatValues(smallScale, bigScale)
    }

    /** 优先处理缩放，再分发单指手势，放大时防止父容器抢占拖动。 */
    // 双击识别需要延迟确认，performClick 由 onSingleTapConfirmed 触发以免重复派发。
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount > 1 || big) parent?.requestDisallowInterceptTouchEvent(true)
        scaleGestureDetector.onTouchEvent(event)
        if (!scaleGestureDetector.isInProgress) {
            gestureDetector.onTouchEvent(event)
        }
        return true
    }

    /** 将确认过的单击交给父类，保留读屏和宿主点击监听器的点击语义。 */
    override fun performClick(): Boolean = super.performClick()

    /** 按缩放进度插入平移量，再以视图中心缩放并绘制位图。 */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val scaleFraction = (currentScale - smallScale) / (bigScale - smallScale)
        canvas.translate(offsetX * scaleFraction, offsetY * scaleFraction)
        canvas.scale(currentScale, currentScale, width / 2f, height / 2f)
        canvas.drawBitmap(bitmap, originalOffsetX, originalOffsetY, paint)
    }

    /** 限制位移范围，避免图片边缘被拖出视口。 */
    private fun fixOffsets() {
        offsetX = min(offsetX, (bitmap.width * bigScale - width) / 2)
        offsetX = max(offsetX, -(bitmap.width * bigScale - width) / 2)
        offsetY = min(offsetY, (bitmap.height * bigScale - height) / 2)
        offsetY = max(offsetY, -(bitmap.height * bigScale - height) / 2)
    }

    /** 离开页面时停止动画和惯性回调，解除对视图的引用。 */
    override fun onDetachedFromWindow() {
        scaleAnimator.cancel()
        scroller.forceFinished(true)
        removeCallbacks(henFlingRunner)
        super.onDetachedFromWindow()
    }

    inner class HenGestureListener : GestureDetector.SimpleOnGestureListener() {
        /** 放大时根据两帧间的手势距离更新位移并检查边界。 */
        override fun onScroll(
            e1: MotionEvent?,
            e2: MotionEvent,
            distanceX: Float,
            distanceY: Float
        ): Boolean {
            if (big) {
                offsetX -= distanceX

                offsetY -= distanceY
                fixOffsets()
                invalidate()
            }
            return false
        }

        /** 以抬手速度启动有边界的惯性滑动并预约下一帧。 */
        override fun onFling(
            e1: MotionEvent?,
            e2: MotionEvent,
            velocityX: Float,
            velocityY: Float
        ): Boolean {
            if (big) {
                scroller.fling(
                    offsetX.toInt(),
                    offsetY.toInt(),
                    velocityX.toInt(),
                    velocityY.toInt(),
                    (-(bitmap.width * bigScale - width) / 2).toInt(),
                    ((bitmap.width * bigScale - width) / 2).toInt(),
                    (-(bitmap.height * bigScale - height) / 2).toInt(),
                    ((bitmap.height * bigScale - height) / 2).toInt(),

                )

                postOnAnimation(henFlingRunner)
            }
            return false
        }

        /** 开始新手势时结束上一轮惯性滑动。 */
        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            return true
        }

        /** 双击识别完成后才向宿主派发独立单击。 */
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean = performClick()

        /** 以双击点为中心在最小和最大缩放比间切换。 */
        override fun onDoubleTap(e: MotionEvent): Boolean {
            big = !big
            if (big) {
                offsetX = (e.x - width / 2f) * (1 - bigScale / smallScale)
                offsetY = (e.y - height / 2f) * (1 - bigScale / smallScale)
                fixOffsets()

                scaleAnimator.start()
            } else {
                scaleAnimator.reverse()
            }
            return true
        }
    }

    inner class HenScaleGestureListener : ScaleGestureDetector.OnScaleGestureListener {
        /** 只接受在合法缩放范围内的增量。 */
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val tempCurrentScale = currentScale * detector.scaleFactor
            if (tempCurrentScale < smallScale || tempCurrentScale > bigScale) {
                return false
            } else {
                currentScale *= detector.scaleFactor
                return true
            }
        }

        /** 停止双击动画并根据双指焦点初始化位移。 */
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            scaleAnimator.cancel()
            offsetX = (detector.focusX - width / 2f) * (1 - bigScale / smallScale)
            offsetY = (detector.focusY - height / 2f) * (1 - bigScale / smallScale)
           return true
        }

        /** 缩放结束后同步放大标志并限制位移。 */
        override fun onScaleEnd(detector: ScaleGestureDetector) {
            big = currentScale > smallScale
            fixOffsets()
        }
    }

    inner class HenFlingRunner : Runnable {
        /** 惯性运动未结束时读取偏移、重绘并预约下一帧。 */
        override fun run() {
            if (scroller.computeScrollOffset()) {
                offsetX = scroller.currX.toFloat()
                offsetY = scroller.currY.toFloat()
                invalidate()
                postOnAnimation(this)
            }
        }
    }
}
