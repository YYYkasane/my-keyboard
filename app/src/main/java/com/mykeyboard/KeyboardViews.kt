package com.mykeyboard

import android.content.Context
import android.graphics.*
import android.view.View
import android.widget.FrameLayout

class KeyboardRootFrame(
    context: Context,
    private val keyboardContainer: View,
    private val bgPhotoView: View,
    private val effectView: View,
    private val touchFxView: View
) : FrameLayout(context) {
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        super.onMeasure(wSpec, hSpec)
        if (keyboardContainer.visibility != View.VISIBLE) return
        val kw = keyboardContainer.measuredWidth; val kh = keyboardContainer.measuredHeight
        if (kw <= 0 || kh <= 0) return
        val cw = MeasureSpec.makeMeasureSpec(kw, MeasureSpec.EXACTLY)
        val ch = MeasureSpec.makeMeasureSpec(kh, MeasureSpec.EXACTLY)
        if (bgPhotoView.visibility == View.VISIBLE) bgPhotoView.measure(cw, ch)
        if (effectView.visibility == View.VISIBLE) effectView.measure(cw, ch)
        if (touchFxView.visibility == View.VISIBLE) touchFxView.measure(cw, ch)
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
        if (br > vr) { val cw = (b.height * vr).toInt(); val x = (b.width - cw) / 2; src.set(x, 0, x + cw, b.height) }
        else { val ch = (b.width / vr).toInt(); val y = (b.height - ch) / 2; src.set(0, y, b.width, y + ch) }
        dst.set(0f, 0f, width.toFloat(), height.toFloat())
        c.drawBitmap(b, src, dst, paint)
    }
}
