package com.mykeyboard

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class ColorWheelView(context: Context) : View(context) {
    var onColorChanged: ((Int, Int) -> Unit)? = null
    private var hue = 45f; private var sat = 0.75f; private var bri = 0.85f
    private var cx = 0f; private var cy = 0f; private var rad = 0f
    private val wp = Paint(Paint.ANTI_ALIAS_FLAG); private val sp = Paint(Paint.ANTI_ALIAS_FLAG); private val dp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 5f; color = Color.WHITE }
    private val wc = intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED)

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh); cx = w / 2f; cy = h / 2f; rad = (min(w, h) / 2f - 22f).coerceAtLeast(10f)
        wp.shader = SweepGradient(cx, cy, wc, null); sp.shader = RadialGradient(cx, cy, rad, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }
    fun setInitialColor(color: Int) { val hsv = FloatArray(3); Color.colorToHSV(color, hsv); hue = hsv[0]; sat = hsv[1]; bri = hsv[2]; invalidate() }
    fun setBrightness(v: Float) { bri = v.coerceIn(0f, 1f); emit(); invalidate() }
    private fun emit() { onColorChanged?.invoke(Color.HSVToColor(floatArrayOf(hue, sat, bri)), Color.HSVToColor(floatArrayOf(hue, sat, 1f))) }

    override fun onDraw(c: Canvas) {
        if (rad <= 0f) return
        c.drawCircle(cx, cy, rad, wp); c.drawCircle(cx, cy, rad, sp)
        dp.color = Color.argb(((1f - bri) * 255f).toInt().coerceIn(0, 255), 0, 0, 0); c.drawCircle(cx, cy, rad, dp)
        val a = Math.toRadians(hue.toDouble())
        c.drawCircle(cx + (cos(a) * sat * rad).toFloat(), cy + (sin(a) * sat * rad).toFloat(), 15f, tp)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (rad <= 0f || (e.action != MotionEvent.ACTION_DOWN && e.action != MotionEvent.ACTION_MOVE)) return false
        parent?.requestDisallowInterceptTouchEvent(true)
        val dx = e.x - cx; val dy = e.y - cy
        hue = (Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 360f) % 360f
        sat = (hypot(dx, dy) / rad).coerceIn(0f, 1f); emit(); invalidate(); return true
    }
}

class BrightnessSliderView(context: Context) : View(context) {
    var onBrightnessChanged: ((Float) -> Unit)? = null
    private var base = Color.parseColor("#D4AF37"); private var bri = 1f
    private val rect = RectF(); private val bp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = Color.argb(140, 255, 255, 255) }
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }

    fun setBaseColor(pureColor: Int) { base = pureColor; invalidate() }
    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val p = 20f; rect.set(p, height * 0.25f, width - p, height * 0.75f)
        bp.shader = LinearGradient(rect.left, 0f, rect.right, 0f, Color.BLACK, base, Shader.TileMode.CLAMP)
        val r = rect.height() / 2f; c.drawRoundRect(rect, r, r, bp); c.drawRoundRect(rect, r, r, sp)
        c.drawCircle(rect.left + bri * rect.width(), height / 2f, r + 6f, tp)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (width <= 40 || (e.action != MotionEvent.ACTION_DOWN && e.action != MotionEvent.ACTION_MOVE)) return false
        parent?.requestDisallowInterceptTouchEvent(true)
        val p = 20f; bri = ((e.x - p) / (width - p * 2f)).coerceIn(0f, 1f)
        onBrightnessChanged?.invoke(bri); invalidate(); return true
    }
}
