package com.mykeyboard

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.*
import kotlin.random.Random

class KeyboardRootFrame(
    context: Context,
    private val keyboardContainer: View,
    private val bgPhotoView: View,
    private val effectView: View,
    private val touchFxView: View
) : FrameLayout(context) {
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val childW = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val wrapH = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        var targetH = 0
        for (i in 0 until childCount) {
            val ch = getChildAt(i)
            if (ch === bgPhotoView || ch === effectView || ch === touchFxView) continue
            if (ch.visibility != View.GONE) {
                ch.measure(childW, wrapH)
                if (ch.measuredHeight > targetH) targetH = ch.measuredHeight
            }
        }
        val exactH = MeasureSpec.makeMeasureSpec(targetH, MeasureSpec.EXACTLY)
        if (keyboardContainer.visibility == View.VISIBLE && targetH > 0) {
            if (bgPhotoView.visibility == View.VISIBLE) bgPhotoView.measure(childW, exactH)
            if (effectView.visibility == View.VISIBLE) effectView.measure(childW, exactH)
            if (touchFxView.visibility == View.VISIBLE) touchFxView.measure(childW, exactH)
        }
        setMeasuredDimension(w, targetH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (keyboardContainer.visibility != View.VISIBLE) return
        val kw = keyboardContainer.measuredWidth; val kh = keyboardContainer.measuredHeight
        if (kw <= 0 || kh <= 0) return
        bgPhotoView.layout(0, 0, kw, kh)
        effectView.layout(0, 0, kw, kh)
        touchFxView.layout(0, 0, kw, kh)
    }
}

class BackgroundImageView(context: Context) : View(context) {
    private var bitmap: Bitmap? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val src = Rect(); private val dst = RectF()

    fun setImage(bmp: Bitmap?) { bitmap = bmp; invalidate() }
    fun hasImage(): Boolean = bitmap?.let { !it.isRecycled } ?: false

    override fun onDraw(c: Canvas) {
        val b = bitmap ?: return
        if (b.isRecycled || width <= 0 || height <= 0 || b.width <= 0 || b.height <= 0) return
        val vr = width.toFloat() / height; val br = b.width.toFloat() / b.height
        if (br > vr) {
            val cw = (b.height * vr).toInt(); val x = (b.width - cw) / 2
            src.set(x, 0, x + cw, b.height)
        } else {
            val ch = (b.width / vr).toInt(); val y = (b.height - ch) / 2
            src.set(0, y, b.width, y + ch)
        }
        dst.set(0f, 0f, width.toFloat(), height.toFloat())
        c.drawBitmap(b, src, dst, paint)
    }
}

class EffectOverlayView(context: Context) : View(context) {
    private data class P(var x: Float, var y: Float, var vx: Float, var vy: Float, var sz: Float, var a: Int, var tx: String = "0", var ph: Float = 0f)
    private var effect = "none"
    private val pts = mutableListOf<P>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastMs = 0L
    private val chars = "01アイウエオカキクケコABCDEF"

    init { isClickable = false; isFocusable = false }
    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    fun setEffect(name: String) {
        if (effect == name && pts.isNotEmpty()) return
        effect = name; pts.clear(); lastMs = 0L
        if (effect != "none" && width > 0 && height > 0) { spawn(width, height); postInvalidateOnAnimation() } else invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (w > 
