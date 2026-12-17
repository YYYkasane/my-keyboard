package com.mykeyboard

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout

class KeyboardRootFrame(
    context: Context, private val kb: View, private val bg: View, private val fx: View, private val tfx: View
) : FrameLayout(context) {
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        super.onMeasure(wSpec, hSpec)
        if (kb.visibility != View.VISIBLE) return
        val w = kb.measuredWidth; val h = kb.measuredHeight
        if (w <= 0 || h <= 0) return
        val cw = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val ch = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        if (bg.visibility == View.VISIBLE) bg.measure(cw, ch)
        if (fx.visibility == View.VISIBLE) fx.measure(cw, ch)
        if (tfx.visibility == View.VISIBLE) tfx.measure(cw, ch)
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(ch, l, t, r, b)
        if (kb.visibility != View.VISIBLE) return
        val w = kb.measuredWidth; val h = kb.measuredHeight
        if (w <= 0 || h <= 0) return
        bg.layout(0, 0, w, h); fx.layout(0, 0, w, h); tfx.layout(0, 0, w, h)
    }
}

class BackgroundImageView(context: Context) : View(context) {
    private var bmp: Bitmap? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val s = Rect(); private val d = RectF()
    fun setImage(b: Bitmap?) { bmp = b; invalidate() }
    fun hasImage(): Boolean = bmp?.let { !it.isRecycled } ?: false
    override fun onDraw(c: Canvas) {
        val b = bmp ?: return
        if (b.isRecycled || width <= 0 || height <= 0 || b.width <= 0 || b.height <= 0) return
        val vr = width.toFloat() / height; val br = b.width.toFloat() / b.height
        if (br > vr) { val cw = (b.height * vr).toInt(); s.set((b.width - cw) / 2, 0, (b.width + cw) / 2, b.height) }
        else { val ch = (b.width / vr).toInt(); s.set(0, (b.height - ch) / 2, b.width, (b.height + ch) / 2) }
        d.set(0f, 0f, width.toFloat(), height.toFloat()); c.drawBitmap(b, s, d, p)
    }
}

class TouchWaveAndSwipeView(context: Context) : View(context) {
    private data class W(val x: Float, val y: Float, val t0: Long)
    private val waves = mutableListOf<W>()
    private val trail = mutableListOf<Pair<Float, Float>>()
    private val path = Path()
    private val wp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private var cols = intArrayOf(Color.parseColor("#22D3EE"), Color.parseColor("#34D399"))
    private var rb = false
    init { isClickable = false; isFocusable = false }
    override fun onTouchEvent(e: MotionEvent?): Boolean = false

    fun setWavePalette(pal: String) {
        rb = pal == "rainbow"
        cols = when (pal) {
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
    fun addTrailPoint(x: Float, y: Float) { if (trail.size >= 60) trail.removeAt(0); trail.add(x to
