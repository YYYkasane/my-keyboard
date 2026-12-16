package com.mykeyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class BackgroundImageView(context: Context) : View(context) {
    private var bitmap: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun setImage(bmp: Bitmap?) {
        bitmap = bmp
        invalidate()
    }

    fun hasImage(): Boolean = bitmap != null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return
        if (width == 0 || height == 0) return
        val scale = maxOf(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        val drawW = (bmp.width * scale).toInt()
        val drawH = (bmp.height * scale).toInt()
        val left = (width - drawW) / 2
        val top = (height - drawH) / 2
        canvas.drawBitmap(bmp, null, Rect(left, top, left + drawW, top + drawH), paint)
    }
}

class KeyboardRootFrame(
    context: Context,
    private val kbView: View,
    private val bgView: View,
    private val overlayView: View
) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var maxW = MeasureSpec.getSize(widthMeasureSpec)
        var maxH = 0

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child === overlayView || child === bgView || child.visibility == View.GONE) continue
            measureChildWithMargins(child, widthMeasureSpec, 0, heightMeasureSpec, 0)
            if (child.measuredWidth > maxW) maxW = child.measuredWidth
            if (child.measuredHeight > maxH) maxH = child.measuredHeight
        }

        if (kbView.visibility != View.GONE) {
            val wSpec = MeasureSpec.makeMeasureSpec(kbView.measuredWidth, MeasureSpec.EXACTLY)
            val hSpec = MeasureSpec.makeMeasureSpec(kbView.measuredHeight, MeasureSpec.EXACTLY)
            if (bgView.visibility != View.GONE) bgView.measure(wSpec, hSpec)
            if (overlayView.visibility != View.GONE) overlayView.measure(wSpec, hSpec)
        }

        setMeasuredDimension(maxW, maxH)
    }
}

class ColorWheelView(context: Context) : View(context) {
    private var hue = 45f
    private var sat = 0.75f
    private var brightness = 1f

    private val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val satPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val darkOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = 6f
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 34f
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    var onColorChanged: ((Int, Int) -> Unit)? = null

    fun setInitialColor(color: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hue = hsv[0]
        sat = hsv[1]
        brightness = hsv[2]
        invalidate()
    }

    fun setBrightness(b: Float) {
        brightness = b.coerceIn(0f, 1f)
        notifyColor()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cx = w / 2f
        cy = h / 2f + 16f
        radius = min(w, h - 40) * 0.44f

        val colors = intArrayOf(
            Color.RED, Color.YELLOW, Color.GREEN,
            Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED
        )
        wheelPaint.shader = SweepGradient(cx, cy, colors, null)
        satPaint.shader = RadialGradient(
            cx, cy, radius,
            Color.WHITE, Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            val dx = event.x - cx
            val dy = event.y - cy
            val dist = hypot(dx, dy)
            sat = (dist / radius).coerceIn(0f, 1f)
            val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            hue = (deg + 360f) % 360f
            notifyColor()
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun notifyColor() {
        val fullColor = Color.HSVToColor(floatArrayOf(hue, sat, brightness))
        val pureColor = Color.HSVToColor(floatArrayOf(hue, sat, 1f))
        onColorChanged?.invoke(fullColor, pureColor)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (radius <= 0f) return

        canvas.drawCircle(cx, cy, radius, wheelPaint)
        canvas.drawCircle(cx, cy, radius, satPaint)

        if (brightness < 1f) {
            darkOverlayPaint.color = Color.argb(((1f - brightness) * 235).toInt(), 0, 0, 0)
            canvas.drawCircle(cx, cy, radius, darkOverlayPaint)
        }

        val rad = Math.toRadians(hue.toDouble())
        val sx = cx + cos(rad).toFloat() * sat * radius
        val sy = cy + sin(rad).toFloat() * sat * radius

        canvas.drawCircle(sx, sy, 18f, ringPaint)

        val name = getColorName(hue, sat, brightness)
        val pillW = pillTextPaint.measureText(name) + 56f
        val pillH = 62f
        val pillLeft = (sx - pillW / 2f).coerceIn(16f, width - pillW - 16f)
        val pillTop = (sy - 95f).coerceAtLeast(8f)

        val activeColor = Color.HSVToColor(floatArrayOf(hue, sat, brightness))
        pillPaint.color = blendWithWhite(activeColor)
        canvas.drawRoundRect(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH, 18f, 18f, pillPaint)

        pillTextPaint.color = Color.parseColor("#18181B")
        canvas.drawText(name, pillLeft + pillW / 2f, pillTop + 42f, pillTextPaint)
    }

    private fun blendWithWhite(c: Int): Int {
        val r = (Color.red(c) * 0.25f + 255 * 0.75f).toInt()
        val g = (Color.green(c) * 0.25f + 255 * 0.75f).toInt()
        val b = (Color.blue(c) * 0.25f + 255 * 0.75f).toInt()
        return Color.rgb(r, g, b)
    }

    private fun getColorName(h: Float, s: Float, v: Float): String {
        if (v < 0.18f) return "Obsidian"
        if (s < 0.16f) return if (v > 0.85f) "White" else "Silver"
        return when {
            h < 18f || h >= 342f -> "Crimson"
            h < 42f -> "Orange"
            h < 68f -> "Gold"
            h < 105f -> "Lime"
            h < 155f -> "Emerald"
            h < 195f -> "Cyan"
            h < 235f -> "Azure"
            h < 265f -> "Indigo"
            h < 305f -> "Lavender"
            else -> "Rose"
        }
    }
}

class BrightnessSliderView(context: Context) : View(context) {
    private var baseColor = Color.parseColor("#D4AF37")
    private var value = 1f
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val thumbInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }

    var onBrightnessChanged: ((Float) -> Unit)? = null

    fun setBaseColor(color: Int) {
        baseColor = color
        updateShader()
        invalidate()
    }

    private fun updateShader() {
        if (width <= 0) return
        barPaint.shader = LinearGradient(
            24f, 0f, width - 24f, 0f,
            Color.BLACK, baseColor,
            Shader.TileMode.CLAMP
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateShader()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            val trackW = (width - 48f).coerceAtLeast(1f)
            value = ((event.x - 24f) / trackW).coerceIn(0f, 1f)
            onBrightnessChanged?.invoke(value)
            invalidate()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cy = height / 2f
        canvas.drawRoundRect(24f, cy - 8f, width - 24f, cy + 8f, 8f, 8f, barPaint)
        val tx = 24f + value * (width - 48f)
        canvas.drawCircle(tx, cy, 20f, thumbOuter)
        canvas.drawCircle(tx, cy, 10f, thumbInner)
    }
}

class EffectOverlayView(context: Context) : View(context) {
    private class Particle(
        var x: Float, var y: Float, var speedY: Float,
        var speedX: Float, var size: Float, var alpha: Int, var char: String
    )
    private class Splash(var x: Float, var y: Float, var radius: Float, var alpha: Int)

    private var mode = "none"
    private val particles = mutableListOf<Particle>()
    private val splashes = mutableListOf<Splash>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val animHandler = Handler(Looper.getMainLooper())
    private var running = false
    private var phase = 0f

    private val ticker = object : Runnable {
        override fun run() {
            if (!running || mode == "none") return
            phase += 0.04f
            updateParticles()
            invalidate()
            animHandler.postDelayed(this, 24L)
        }
    }

    init {
        isClickable = false
        isFocusable = false
    }

    fun setEffect(newMode: String) {
        mode = newMode
        particles.clear()
        splashes.clear()
        animHandler.removeCallbacks(ticker)
        if (mode == "none") {
            running = false
            invalidate()
        } else {
            running = true
            initParticles()
            animHandler.post(ticker)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (mode != "none") {
            particles.clear()
            splashes.clear()
            initParticles()
        }
    }

    private fun initParticles() {
        val w = if (width > 0) width.toFloat() else 1000f
        val h = if (height > 0) height.toFloat() else 600f
        val count = when (mode) {
            "snow" -> 42; "matrix" -> 36; "stars" -> 34
            "rain" -> 105; "fire" -> 48; "sakura" -> 28; "cyber" -> 32
            else -> 0
        }
        for (i in 0 until count) {
            particles.add(
                Particle(
                    x = Random.nextFloat() * w,
                    y = Random.nextFloat() * h,
                    speedY = when (mode) {
                        "snow" -> Random.nextFloat() * 2.5f + 1.2f
                        "matrix" -> Random.nextFloat() * 6f + 4.5f
                        "rain" -> Random.nextFloat() * 18f + 22f
                        "fire" -> -(Random.nextFloat() * 4.5f + 2f)
                        "sakura" -> Random.nextFloat() * 2.2f + 1.4f
                        "cyber" -> -(Random.nextFloat() * 3f + 1.5f)
                        else -> 0f
                    },
                    speedX = when (mode) {
                        "snow" -> (Random.nextFloat() - 0.5f) * 1.4f
                        "rain" -> -4.5f
                        "fire" -> (Random.nextFloat() - 0.5f) * 2.2f
                        "sakura" -> Random.nextFloat() * 1.8f + 0.6f
                        else -> 0f
                    },
                    size = when (mode) {
                        "snow" -> Random.nextFloat() * 5f + 3f
                        "matrix" -> Random.nextFloat() * 14f + 18f
                        "stars" -> Random.nextFloat() * 4f + 2f
                        "rain" -> Random.nextFloat() * 22f + 22f
                        "sakura" -> Random.nextFloat() * 7f + 6f
                        else -> Random.nextFloat() * 4.5f + 2.5f
                    },
                    alpha = Random.nextInt(90, 230),
                    char = if (Random.nextBoolean()) "1" else "0"
                )
            )
        }
    }

    private fun updateParticles() {
        if (width == 0 || height == 0) return
        for (p in particles) {
            when (mode) {
                "snow" -> {
                    p.y += p.speedY; p.x += p.speedX
                    if (p.y > height) { p.y = -10f; p.x = Random.nextFloat() * width }
                }
                "sakura" -> {
                    p.y += p.speedY; p.x += p.speedX + sin(phase + p.y * 0.02f) * 1.2f
                    if (p.y > height || p.x > width + 20f) { p.y = -15f; p.x = Random.nextFloat() * width }
                }
                "matrix" -> {
                    p.y += p.speedY
                    if (Random.nextInt(8) == 0) p.char = if (Random.nextBoolean()) "1" else "0"
                    if (p.y > height + 20f) { p.y = -20f; p.x = Random.nextFloat() * width }
                }
                "rain" -> {
                    p.y += p.speedY; p.x += p.speedX
                    if (p.x < 0f) p.x += width
                    if (p.y > height) {
                        if (Random.nextInt(3) == 0 && splashes.size < 25) splashes.add(Splash(p.x, height - 4f, 2f, 180))
                        p.y = -Random.nextFloat() * 60f; p.x = Random.nextFloat() * width
                    }
                }
                "fire", "cyber" -> {
                    p.y += p.speedY; p.x += p.speedX; p.alpha -= 2
                    if (p.y < 0f || p.alpha <= 25) { p.y = height + 6f; p.x = Random.nextFloat() * width; p.alpha = Random.nextInt(150, 235) }
                }
                "stars" -> {
                    p.alpha = (p.alpha + Random.nextInt(-20, 21)).coerceIn(40, 235)
                }
            }
        }
        val it = splashes.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.radius += 2.2f; s.alpha -= 24
            if (s.alpha <= 0) it.remove()
        }
    }

    private fun drawSubtleEdgeGlow(canvas: Canvas, glowColor: Int) {
        val w = width.toFloat(); val h = height.toFloat(); val edge = 24f
        glowPaint.shader = LinearGradient(0f, 0f, 0f, edge, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, edge, glowPaint)
        glowPaint.shader = LinearGradient(0f, h, 0f, h - edge, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, h - edge, w, h, glowPaint)
        glowPaint.shader = LinearGradient(0f, 0f, edge, 0f, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, edge, h, glowPaint)
        glowPaint.shader = LinearGradient(w, 0f, w - edge, 0f, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(w - edge, 0f, w, h, glowPaint)
        glowPaint.shader = null
        glowPaint.style = Paint.Style.STROKE; glowPaint.strokeWidth = 1.5f; glowPaint.color = glowColor
        canvas.drawRect(1f, 1f, w - 1f, h - 1f, glowPaint)
        glowPaint.style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (mode == "none") return

        val glowColor = when (mode) {
            "matrix" -> Color.argb(42, 0, 200, 70)
            "snow" -> Color.argb(38, 125, 211, 252)
            "rain" -> Color.argb(40, 59, 130, 246)
            "stars" -> Color.argb(38, 168, 85, 247)
            "fire" -> Color.argb(44, 234, 88, 12)
            "sakura" -> Color.argb(40, 244, 114, 182)
            "cyber" -> Color.argb(42, 6, 182, 212)
            "aurora" -> Color.argb(38, 16, 185, 129)
            else -> Color.TRANSPARENT
        }
        drawSubtleEdgeGlow(canvas, glowColor)

        if (mode == "aurora") {
            val shift = (sin(phase) * 0.5f + 0.5f) * width
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                shift - width * 0.6f, 0f, shift + width * 0.6f, height.toFloat(),
                intArrayOf(Color.argb(26, 16, 185, 129), Color.argb(24, 139, 92, 246), Color.argb(20, 6, 182, 212)),
                null, Shader.TileMode.MIRROR
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
            return
        }

        for (p in particles) {
            when (mode) {
                "snow" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 255, 255, 255); canvas.drawCircle(p.x, p.y, p.size, paint) }
                "sakura" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 249, 168, 212); canvas.drawOval(p.x, p.y, p.x + p.size, p.y + p.size * 0.6f, paint) }
                "matrix" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 34, 197, 94); paint.textSize = p.size; paint.typeface = Typeface.MONOSPACE; canvas.drawText(p.char, p.x, p.y, paint) }
                "stars" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 250, 204, 21); canvas.drawCircle(p.x, p.y, p.size, paint) }
                "rain" -> { paint.style = Paint.Style.STROKE; paint.color = Color.argb(p.alpha, 147, 197, 253); paint.strokeWidth = if (p.size > 34f) 3f else 1.8f; canvas.drawLine(p.x, p.y, p.x - 6f, p.y + p.size, paint) }
                "fire" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 251, 146, 60); canvas.drawCircle(p.x, p.y, p.size, paint) }
                "cyber" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 34, 211, 238); canvas.drawRect(p.x, p.y, p.x + p.size, p.y + p.size, paint) }
            }
        }

        if (mode == "rain") {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f
            for (s in splashes) {
                paint.color = Color.argb(s.alpha, 191, 219, 254)
                canvas.drawArc(s.x - s.radius, s.y - s.radius * 0.5f, s.x + s.radius, s.y + s.radius * 0.5f, 180f, 180f, false, paint)
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
        animHandler.removeCallbacks(ticker)
    }
}
