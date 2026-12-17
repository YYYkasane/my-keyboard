package com.mykeyboard

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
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

class TouchWaveAndSwipeView(context: Context) : View(context) {
    private data class W(val x: Float, val y: Float, val t0: Long, val dur: Long = 460L)
    private val waves = mutableListOf<W>()
    private val trail = mutableListOf<Pair<Float, Float>>()
    private val path = Path()
    private val wp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private var colors = intArrayOf(Color.parseColor("#22D3EE"), Color.parseColor("#34D399"))
    private var rainbow = false

    init { isClickable = false; isFocusable = false }
    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    fun setWavePalette(palette: String) {
        rainbow = palette == "rainbow"
        colors = when (palette) {
            "pink_purple" -> intArrayOf(Color.parseColor("#F472B6"), Color.parseColor("#A855F7"))
            "gold_orange" -> intArrayOf(Color.parseColor("#FACC15"), Color.parseColor("#F97316"))
            "ocean" -> intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#2563EB"))
            "sunset" -> intArrayOf(Color.parseColor("#FB7185"), Color.parseColor("#F59E0B"))
            "rainbow" -> intArrayOf(Color.CYAN, Color.MAGENTA, Color.YELLOW)
            "white" -> intArrayOf(Color.WHITE, Color.parseColor("#CBD5E1"))
            else -> intArrayOf(Color.parseColor("#22D3EE"), Color.parseColor("#34D399"))
        }
        invalidate()
    }

    fun triggerWave(x: Float, y: Float) { if (waves.size >= 8) waves.removeAt(0); waves.add(W(x, y, SystemClock.uptimeMillis())); postInvalidateOnAnimation() }
    fun startTrail(x: Float, y: Float) { trail.clear(); trail.add(x to y); invalidate() }
    fun addTrailPoint(x: Float, y: Float) { if (trail.size >= 60) trail.removeAt(0); trail.add(x to y); invalidate() }
    fun clearTrail() { trail.clear(); invalidate() }
    private fun wa(col: Int, a: Int) = Color.argb(a.coerceIn(0, 255), Color.red(col), Color.green(col), Color.blue(col))

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val now = SystemClock.uptimeMillis(); val it = waves.iterator()
        while (it.hasNext()) {
            val w = it.next(); val t = (now - w.t0).toFloat() / w.dur
            if (t >= 1f) { it.remove(); continue }
            val r = 18f + (1f - (1f - t) * (1f - t)) * 185f; val a = ((1f - t) * 140f).toInt()
            val c1 = if (rainbow) Color.HSVToColor(floatArrayOf((now * 0.35f) % 360f, 0.9f, 1f)) else colors.first()
            val c2 = if (rainbow) Color.HSVToColor(floatArrayOf((now * 0.35f + 120f) % 360f, 0.9f, 1f)) else colors.last()
            wp.style = Paint.Style.FILL
            wp.shader = RadialGradient(w.x, w.y, r, intArrayOf(wa(c1, a), wa(c2
