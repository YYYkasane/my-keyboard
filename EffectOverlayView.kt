package com.mykeyboard

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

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
        if (w > 0 && h > 0 && effect != "none") spawn(w, h)
    }

    private fun spawn(w: Int, h: Int) {
        pts.clear()
        val n = when (effect) { "matrix" -> 28; "rain" -> 42; "snow" -> 38; "sakura" -> 22; "stars" -> 36; "fire" -> 30; else -> 0 }
        repeat(n) {
            val vy = when (effect) { "rain" -> 380f + Random.nextFloat() * 260f; "matrix" -> 110f + Random.nextFloat() * 140f; "snow" -> 35f + Random.nextFloat() * 55f; "sakura" -> 45f + Random.nextFloat() * 50f; "fire" -> -(55f + Random.nextFloat() * 90f); else -> 0f }
            val sz = when (effect) { "matrix" -> 24f + Random.nextFloat() * 10f; "rain" -> 18f + Random.nextFloat() * 14f; "snow" -> 3f + Random.nextFloat() * 5f; "sakura" -> 7f + Random.nextFloat() * 6f; "fire" -> 3f + Random.nextFloat() * 5f; else -> 2f + Random.nextFloat() * 3.5f }
            pts.add(P(Random.nextFloat() * w, Random.nextFloat() * h, (Random.nextFloat() - 0.5f) * 35f, vy, sz, 110 + Random.nextInt(130), chars[Random.nextInt(chars.length)].toString(), Random.nextFloat() * 6.28f))
        }
    }

    override fun onDraw(c: Canvas) {
        if (effect == "none" || visibility != VISIBLE || width <= 0 || height <= 0) return
        val now = SystemClock.uptimeMillis()
        val dt = if (lastMs == 0L) 0.016f else ((now - lastMs) / 1000f).coerceIn(0.001f, 0.05f)
        lastMs = now; val w = width.toFloat(); val h = height.toFloat()
        when (effect) {
            "aurora" -> {
                val mid = (0.5f + sin(now * 0.0012).toFloat() * 0.25f).coerceIn(0.2f, 0.8f)
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(0f, 0f, w, h, intArrayOf(Color.argb(60, 16, 185, 129), Color.argb(55, 56, 189, 248), Color.argb(60, 168, 85, 247)), floatArrayOf(0f, mid, 1f), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, paint); paint.shader = null
            }
            "cyber" -> {
                paint.shader = null; paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Color.argb(38, 34, 211, 238)
                val step = 68f; var gx = 0f; while (gx < w) { c.drawLine(gx, 0f, gx, h, paint); gx += step }
                var gy = (now * 0.05f) % step; while (gy < h) { c.drawLine(0f, gy, w, gy, paint); gy += step }
                val sy = (now * 0.14f) % h; paint.style = Paint.Style.FILL; paint.color = Color.argb(85, 244, 114, 182); c.drawRect(0f, sy, w, sy + 5f, paint)
            }
            else -> {
                if (pts.isEmpty()) spawn(width, height)
                paint.shader = null; paint.style = Paint.Style.FILL
                for (p in pts) {
                    p.x += p.vx * dt; p.y += p.vy * dt
                    if (effect == "sakura" || effect == "snow") p.x += sin((now * 0.002f + p.ph).toDouble()).toFloat() * 18f * dt
                    if (effect == "fire") { if (p.y < -10f) { p.y = h + 10f; p.x = Random.nextFloat() * w } }
                    else if (effect != "stars" && p.y > h + 20f) { p.y = -16f; p.x = Random.nextFloat() * w; if (effect == "matrix") p.tx = chars[Random.nextInt(chars.length)].toString() }
                    if (p.x < -20f) p.x = w + 10f; if (p.x > w + 20f) p.x = -10f
                    when (effect) {
                        "snow" -> { paint.color = Color.argb(p.a, 255, 255, 255); c.drawCircle(p.x, p.y, p.sz, paint) }
                        "rain" -> { paint.color = Color.argb(p.a.coerceAtMost(170), 125, 211, 252); paint.strokeWidth = 2.5f; c.drawLine(p.x, p.y, p.x - 4f, p.y + p.sz, paint) }
                        "matrix" -> { paint.textSize = p.sz; paint.color = Color.argb(p.a.coerceAtMost(190), 34, 197, 94); c.drawText(p.tx, p.x, p.y, paint); paint.color = Color.argb((p.a / 2).coerceAtLeast(30), 22, 163, 74); c.drawText(p.tx, p.x, p.y - p.sz * 0.9f, paint) }
                        "sakura" -> { paint.color = Color.argb(p.a.coerceAtMost(195), 249, 168, 212); c.drawOval(p.x - p.sz, p.y - p.sz * 0.6f, p.x + p.sz, p.y + p.sz * 0.6f, paint) }
                        "stars" -> { val tw = ((sin((now * 0.004f + p.ph).toDouble()) + 1.0) * 0.5).toFloat(); paint.color = Color.argb((45 + tw * 195).toInt(), 255, 250, 210); c.drawCircle(p.x, p.y, p.sz * (0.6f + tw * 0.5f), paint) }
                        "fire" -> { paint.color = Color.argb(p.a.coerceAtMost(210), 251, 146, 60); c.drawCircle(p.x, p.y, p.sz, paint); paint.color = Color.argb(140, 254, 240, 138); c.drawCircle(p.x, p.y, p.sz * 0.45f, paint) }
                    }
                }
            }
        }
        postInvalidateOnAnimation()
    }
}
