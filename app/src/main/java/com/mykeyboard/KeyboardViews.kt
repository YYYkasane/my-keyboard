package com.mykeyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class KeyboardRootFrame(
    context: Context,
    private val kbContainer: View,
    private val bgView: View,
    private val fxView: View,
    private val touchView: View
) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val w = measuredWidth; val h = measuredHeight
        if (w > 0 && h > 0) {
            val ws = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
            val hs = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
            if (bgView.visibility != GONE) bgView.measure(ws, hs)
            if (fxView.visibility != GONE) fxView.measure(ws, hs)
            if (touchView.visibility != GONE) touchView.measure(ws, hs)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val w = right - left; val h = bottom - top
        if (w > 0 && h > 0) {
            if (bgView.visibility != GONE) bgView.layout(0, 0, w, h)
            if (fxView.visibility != GONE) fxView.layout(0, 0, w, h)
            if (touchView.visibility != GONE) touchView.layout(0, 0, w, h)
        }
    }
}

class BackgroundImageView(context: Context) : View(context) {
    private var bmp: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val src = Rect()
    private val dst = RectF()

    fun setImage(bitmap: Bitmap?) { bmp = bitmap; invalidate() }
    fun hasImage(): Boolean = bmp?.let { !it.isRecycled } == true

    override fun onDraw(canvas: Canvas) {
        val b = bmp ?: return
        if (b.isRecycled || width <= 0 || height <= 0 || b.width <= 0 || b.height <= 0) return
        val scale = maxOf(width.toFloat() / b.width, height.toFloat() / b.height)
        val cw = (width / scale).toInt().coerceIn(1, b.width)
        val ch = (height / scale).toInt().coerceIn(1, b.height)
        val sx = ((b.width - cw) / 2).coerceAtLeast(0)
        val sy = ((b.height - ch) / 2).coerceAtLeast(0)
        src.set(sx, sy, sx + cw, sy + ch)
        dst.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawBitmap(b, src, dst, paint)
    }
}

class EffectOverlayView(context: Context) : View(context) {
    private class P(var x: Float, var y: Float, var sp: Float, var sz: Float, var ph: Float, var al: Int, var ch: String)
    private var effect = "none"
    private val particles = mutableListOf<P>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrixChars = "01アイウエオカキクケコ"
    private var time = 0f

    init { isClickable = false; isFocusable = false }
    override fun onTouchEvent(event: MotionEvent): Boolean = false

    fun setEffect(name: String) {
        effect = name
        initParticles(width, height)
        if (name != "none" && visibility == VISIBLE) postInvalidateOnAnimation() else invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        initParticles(w, h)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && effect != "none") postInvalidateOnAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (effect != "none" && visibility == VISIBLE) postInvalidateOnAnimation()
    }

    private fun initParticles(w: Int, h: Int) {
        particles.clear()
        if (w <= 0 || h <= 0 || effect == "none" || effect == "aurora" || effect == "cyber") return
        val count = when (effect) { "rain" -> 34; "matrix" -> 26; "snow" -> 30; "stars" -> 36; else -> 22 }
        repeat(count) {
            particles.add(P(
                x = Random.nextFloat() * w,
                y = Random.nextFloat() * h,
                sp = 1.2f + Random.nextFloat() * 3.2f,
                sz = 2f + Random.nextFloat() * 4f,
                ph = Random.nextFloat() * 6.28f,
                al = 100 + Random.nextInt(140),
                ch = matrixChars[Random.nextInt(matrixChars.length)].toString()
            ))
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (effect == "none" || width <= 0 || height <= 0) return
        val w = width.toFloat(); val h = height.toFloat()
        time += 0.03f
        when (effect) {
            "aurora" -> {
                val shift = sin(time * 0.7f) * w * 0.25f
                paint.shader = LinearGradient(
                    shift, 0f, w + shift, h,
                    intArrayOf(Color.argb(65, 0, 255, 170), Color.argb(70, 56, 189, 248), Color.argb(55, 168, 85, 247)),
                    null, Shader.TileMode.MIRROR
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
            }
            "cyber" -> {
                paint.shader = null; paint.strokeWidth = 2f
                paint.color = Color.argb(50, 244, 114, 182)
                var gx = (time * 18f) % 48f
                while (gx < w) { canvas.drawLine(gx, 0f, gx, h, paint); gx += 48f }
                val barY = ((time * 95f) % (h + 60f)) - 30f
                paint.color = Color.argb(110, 56, 189, 248)
                canvas.drawLine(0f, barY, w, barY, paint)
            }
            "snow" -> for (p in particles) {
                p.y += p.sp * 0.8f; p.x += sin(time + p.ph) * 0.8f
                if (p.y > h) { p.y = -6f; p.x = Random.nextFloat() * w }
                paint.color = Color.argb(p.al, 255, 255, 255)
                canvas.drawCircle(p.x, p.y, p.sz, paint)
            }
            "rain" -> {
                paint.strokeWidth = 2.2f
                for (p in particles) {
                    p.y += p.sp * 4.2f; p.x -= p.sp * 0.7f
                    if (p.y > h) { p.y = -20f; p.x = Random.nextFloat() * w }
                    paint.color = Color.argb(p.al, 125, 211, 252)
                    canvas.drawLine(p.x, p.y, p.x - 4f, p.y + 18f, paint)
                }
            }
            "sakura" -> for (p in particles) {
                p.y += p.sp * 0.7f; p.x += sin(time * 1.4f + p.ph) * 1.5f
                if (p.y > h) { p.y = -10f; p.x = Random.nextFloat() * w }
                paint.color = Color.argb(p.al, 255, 165, 200)
                canvas.drawOval(p.x - p.sz * 1.3f, p.y - p.sz * 0.7f, p.x + p.sz * 1.3f, p.y + p.sz * 0.7f, paint)
            }
            "matrix" -> {
                paint.textSize = 24f
                for (p in particles) {
                    p.y += p.sp * 2.2f
                    if (p.y > h + 20f) { p.y = -20f; p.x = Random.nextFloat() * w; p.ch = matrixChars[Random.nextInt(matrixChars.length)].toString() }
                    paint.color = Color.argb(p.al, 34, 255, 102)
                    canvas.drawText(p.ch, p.x, p.y, paint)
                }
            }
            "stars" -> for (p in particles) {
                val tw = ((sin(time * 2.4f + p.ph) + 1f) * 0.5f * 200).toInt().coerceIn(25, 240)
                paint.color = Color.argb(tw, 255, 244, 200)
                canvas.drawCircle(p.x, p.y, p.sz * 0.75f, paint)
            }
            "fire" -> for (p in particles) {
                p.y -= p.sp * 1.6f; p.x += sin(time * 2f + p.ph) * 1.1f
                if (p.y < -10f) { p.y = h + 10f; p.x = Random.nextFloat() * w }
                paint.color = Color.argb(p.al, 255, (110 + Random.nextInt(120)).coerceAtMost(255), 35)
                canvas.drawCircle(p.x, p.y, p.sz * 0.9f, paint)
            }
        }
        if (isAttachedToWindow && visibility == VISIBLE) postInvalidateOnAnimation()
    }
}

class TouchWaveAndSwipeView(context: Context) : View(context) {
    private class Wave(val x: Float, val y: Float, val t0: Long, val c1: Int, val c2: Int)
    private var palette = "cyan_green"
    private val waves = mutableListOf<Wave>()
    private val trail = mutableListOf<Pair<Float, Float>>()
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val density = context.resources.displayMetrics.density

    init { isClickable = false; isFocusable = false }
    override fun onTouchEvent(event: MotionEvent): Boolean = false

    fun setWavePalette(name: String) { palette = name; invalidate() }

    private fun colors(): Pair<Int, Int> = when (palette) {
        "pink_purple" -> Color.parseColor("#FF2E93") to Color.parseColor("#A855F7
