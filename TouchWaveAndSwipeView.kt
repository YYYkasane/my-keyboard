package com.mykeyboard

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View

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
            wp.shader = RadialGradient(w.x, w.y, r, intArrayOf(wa(c1, a), wa(c2, a / 2), Color.TRANSPARENT), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(w.x, w.y, r, wp)
            wp.shader = null; wp.style = Paint.Style.STROKE; wp.strokeWidth = 3f; wp.color = wa(c1, (a * 0.9f).toInt())
            c.drawCircle(w.x, w.y, r * 0.9f, wp)
        }
        if (trail.size >= 2) {
            path.reset(); path.moveTo(trail[0].first, trail[0].second)
            for (i in 1 until trail.size) path.lineTo(trail[i].first, trail[i].second)
            val p0 = trail.first(); val p1 = trail.last()
            val ex = if (p0.first == p1.first && p0.second == p1.second) p1.first + 1f else p1.first
            tp.shader = LinearGradient(p0.first, p0.second, ex, p1.second, colors, null, Shader.TileMode.CLAMP)
            tp.strokeWidth = 18f; tp.alpha = 95; c.drawPath(path, tp)
            tp.strokeWidth = 7f; tp.alpha = 240; c.drawPath(path, tp); tp.shader = null
        }
        if (waves.isNotEmpty()) postInvalidateOnAnimation()
    }
}
