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

    fun setImage(bmp: Bitmap?) { bitmap = bmp; invalidate() }
    fun hasImage(): Boolean = bitmap != null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return
        if (width == 0 || height == 0) return
        val scale = maxOf(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        val drawW = (bmp.width * scale).toInt()
        val drawH = (bmp.height * scale).toInt()
        canvas.drawBitmap(bmp, null, Rect((width - drawW) / 2, (height - drawH) / 2, (width + drawW) / 2, (height + drawH) / 2), paint)
    }
}

class KeyboardRootFrame(
    context: Context,
    private val kbView: View,
    private val bgView: View,
    private val overlayView: View,
    private val touchFxView: View
) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var maxW = MeasureSpec.getSize(widthMeasureSpec)
        var maxH = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child === overlayView || child === bgView || child === touchFxView || child.visibility == View.GONE) continue
            measureChildWithMargins(child, widthMeasureSpec, 0, heightMeasureSpec, 0)
            if (child.measuredWidth > maxW) maxW = child.measuredWidth
            if (child.measuredHeight > maxH) maxH = child.measuredHeight
        }
        if (kbView.visibility != View.GONE) {
            val wSpec = MeasureSpec.makeMeasureSpec(kbView.measuredWidth, MeasureSpec.EXACTLY)
            val hSpec = MeasureSpec.makeMeasureSpec(kbView.measuredHeight, MeasureSpec.EXACTLY)
            if (bgView.visibility != View.GONE) bgView.measure(wSpec, hSpec)
            if (overlayView.visibility != View.GONE) overlayView.measure(wSpec, hSpec)
            if (touchFxView.visibility != View.GONE) touchFxView.measure(wSpec, hSpec)
        }
        setMeasuredDimension(maxW, maxH)
    }
}

class TouchWaveAndSwipeView(context: Context) : View(context) {
    private class Wave(val x: Float, val y: Float, var radius: Float, var alpha: Int, val c1: Int, val c2: Int)

    private val waves = mutableListOf<Wave>()
    private val trailPoints = mutableListOf<Pair<Float, Float>>()
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 14f
    }
    private val trailPath = Path()
    private val animHandler = Handler(Looper.getMainLooper())
    private var running = false
    private var wavePalette = "cyan_green"

    private val ticker = object : Runnable {
        override fun run() {
            if (waves.isEmpty()) { running = false; return }
            val it = waves.iterator()
            while (it.hasNext()) {
                val w = it.next()
                w.radius += 26f
                w.alpha -= 11
                if (w.alpha <= 0) it.remove()
            }
            invalidate()
            if (waves.isNotEmpty()) animHandler.postDelayed(this, 16L) else running = false
        }
    }

    init { isClickable = false; isFocusable = false }

    fun setWavePalette(palette: String) { wavePalette = palette }

    private fun getPaletteColors(): Pair<Int, Int> = when (wavePalette) {
        "cyan_green" -> Color.parseColor("#06B6D4") to Color.parseColor("#10B981")
        "pink_purple" -> Color.parseColor("#EC4899") to Color.parseColor("#8B5CF6")
        "gold_orange" -> Color.parseColor("#FACC15") to Color.parseColor("#F97316")
        "ocean" -> Color.parseColor("#3B82F6") to Color.parseColor("#22D3EE")
        "sunset" -> Color.parseColor("#EF4444") to Color.parseColor("#F59E0B")
        "rainbow" -> Color.HSVToColor(floatArrayOf(Random.nextFloat() * 360f, 0.9f, 1f)) to Color.HSVToColor(floatArrayOf(Random.nextFloat() * 360f, 0.9f, 1f))
        else -> Color.WHITE to Color.parseColor("#94A3B8")
    }

    fun triggerWave(x: Float, y: Float) {
        val (c1, c2) = getPaletteColors()
        waves.add(Wave(x, y, 24f, 185, c1, c2))
        if (!running) { running = true; animHandler.post(ticker) }
        invalidate()
    }

    fun startTrail(x: Float, y: Float) {
        trailPoints.clear()
        trailPoints.add(x to y)
        invalidate()
    }

    fun addTrailPoint(x: Float, y: Float) {
        trailPoints.add(x to y)
        if (trailPoints.size > 48) trailPoints.removeAt(0)
        invalidate()
    }

    fun clearTrail() {
        trailPoints.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (w in waves) {
            val a1 = w.alpha.coerceIn(0, 255)
            val a2 = (w.alpha * 0.55f).toInt().coerceIn(0, 255)
            val col1 = Color.argb(a1, Color.red(w.c1), Color.green(w.c1), Color.blue(w.c1))
            val col2 = Color.argb(a2, Color.red(w.c2), Color.green(w.c2), Color.blue(w.c2))
            wavePaint.shader = RadialGradient(
                w.x, w.y, w.radius.coerceAtLeast(1f),
                intArrayOf(col1, col2, Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w.x, w.y, w.radius, wavePaint)
        }
        wavePaint.shader = null

        if (trailPoints.size >= 2) {
            val (c1, c2) = getPaletteColors()
            trailPath.reset()
            trailPath.moveTo(trailPoints[0].first, trailPoints[0].second)
            for (i in 1 until trailPoints.size) {
                trailPath.lineTo(trailPoints[i].first, trailPoints[i].second)
            }
            trailPaint.shader = LinearGradient(
                trailPoints.first().first, trailPoints.first().second,
                trailPoints.last().first, trailPoints.last().second,
                Color.argb(80, Color.red(c1), Color.green(c1), Color.blue(c1)),
                Color.argb(235, Color.red(c2), Color.green(c2), Color.blue(c2)),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(trailPath, trailPaint)
            trailPaint.shader = null
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
        animHandler.removeCallbacks(ticker)
    }
}

class ColorWheelView(context: Context) : View(context) {
    private var hue = 45f; private var sat = 0.75f; private var brightness = 1f
    private val wheelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val satPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val darkOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 6f }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 34f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private var cx = 0f; private var cy = 0f; private var radius = 0f

    var onColorChanged: ((Int, Int) -> Unit)? = null

    fun setInitialColor(color: Int) {
        val hsv = FloatArray(3); Color.colorToHSV(color, hsv)
        hue = hsv[0]; sat = hsv[1]; brightness = hsv[2]; invalidate()
    }

    fun setBrightness(b: Float) { brightness = b.coerceIn(0f, 1f); notifyColor(); invalidate() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cx = w / 2f; cy = h / 2f + 16f; radius = min(w, h - 40) * 0.44f
        wheelPaint.shader = SweepGradient(cx, cy, intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED), null)
        satPaint.shader = RadialGradient(cx, cy, radius, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            val dx = event.x - cx; val dy = event.y - cy
            sat = (hypot(dx, dy) / radius).coerceIn(0f, 1f)
            hue = (Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 360f) % 360f
            notifyColor(); invalidate(); return true
        }
        return super.onTouchEvent(event)
    }

    private fun notifyColor() {
        onColorChanged?.invoke(Color.HSVToColor(floatArrayOf(hue, sat, brightness)), Color.HSVToColor(floatArrayOf(hue, sat, 1f)))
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
        val pillLeft = (sx - pillW / 2f).coerceIn(16f, width - pillW - 16f)
        val pillTop = (sy - 95f).coerceAtLeast(8f)
        val activeColor = Color.HSVToColor(floatArrayOf(hue, sat, brightness))
        pillPaint.color = Color.rgb((Color.red(activeColor) * 0.25f + 191).toInt(), (Color.green(activeColor) * 0.25f + 191).toInt(), (Color.blue(activeColor) * 0.25f + 191).toInt())
        canvas.drawRoundRect(pillLeft, pillTop, pillLeft + pillW, pillTop + 62f, 18f, 18f, pillPaint)
        pillTextPaint.color = Color.parseColor("#18181B")
        canvas.drawText(name, pillLeft + pillW / 2f, pillTop + 42f, pillTextPaint)
    }

    private fun getColorName(h: Float, s: Float, v: Float): String {
        if (v < 0.18f) return "Obsidian"
        if (s < 0.16f) return if (v > 0.85f) "White" else "Silver"
        return when {
            h < 18f || h >= 342f -> "Crimson"; h < 42f -> "Orange"; h < 68f -> "Gold"
            h < 105f -> "Lime"; h < 155f -> "Emerald"; h < 195f -> "Cyan"
            h < 235f -> "Azure"; h < 265f -> "Indigo"; h < 305f -> "Lavender"; else -> "Rose"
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

    fun setBaseColor(color: Int) { baseColor = color; updateShader(); invalidate() }
    private fun updateShader() {
        if (width <= 0) return
        barPaint.shader = LinearGradient(24f, 0f, width - 24f, 0f, Color.BLACK, baseColor, Shader.TileMode.CLAMP)
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); updateShader() }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            value = ((event.x - 24f) / (width - 48f).coerceAtLeast(1f)).coerceIn(0f, 1f)
            onBrightnessChanged?.invoke(value); invalidate(); return true
        }
        return super.onTouchEvent(event)
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cy = height / 2f
        canvas.drawRoundRect(24f, cy - 8f, width - 24f, cy + 8f, 8f, 8f, barPaint)
        val tx = 24f + value * (width - 48f)
        canvas.drawCircle(tx, cy, 20f, thumbOuter); canvas.drawCircle(tx, cy, 10f, thumbInner)
    }
}

class EffectOverlayView(context: Context) : View(context) {
    private class Particle(var x: Float, var y: Float, var speedY: Float, var speedX: Float, var size: Float, var alpha: Int, var char: String)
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
            phase += 0.05f; updateParticles(); invalidate(); animHandler.postDelayed(this, 22L)
        }
    }

    init { isClickable = false; isFocusable = false }

    fun setEffect(newMode: String) {
        mode = newMode; particles.clear(); splashes.clear(); animHandler.removeCallbacks(ticker)
        if (mode == "none") { running = false; invalidate() }
        else { running = true; initParticles(); animHandler.post(ticker) }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (mode != "none") { particles.clear(); splashes.clear(); initParticles() }
    }

    private fun initParticles() {
        val w = if (width > 0) width.toFloat() else 1000f
        val h = if (height > 0) height.toFloat() else 700f
        val count = when (mode) { "snow" -> 68; "matrix" -> 58; "stars" -> 55; "rain" -> 145; "fire" -> 75; "sakura" -> 48; "cyber" -> 52; else -> 0 }
        for (i in 0 until count) {
            particles.add(Particle(
                x = Random.nextFloat() * w, y = Random.nextFloat() * h,
                speedY = when (mode) { "snow" -> Random.nextFloat() * 3.5f + 1.8f; "matrix" -> Random.nextFloat() * 8f + 6f; "rain" -> Random.nextFloat() * 22f + 26f; "fire" -> -(Random.nextFloat() * 6f + 3f); "sakura" -> Random.nextFloat() * 3f + 2f; "cyber" -> -(Random.nextFloat() * 4.5f + 2f); else -> 0f },
                speedX = when (mode) { "snow" -> (Random.nextFloat() - 0.5f) * 2.0f; "rain" -> -5.5f; "fire" -> (Random.nextFloat() - 0.5f) * 3.2f; "sakura" -> Random.nextFloat() * 2.5f + 0.8f; else -> 0f },
                size = when (mode) { "snow" -> Random.nextFloat() * 7.5f + 4.5f; "matrix" -> Random.nextFloat() * 18f + 22f; "stars" -> Random.nextFloat() * 6f + 3.5f; "rain" -> Random.nextFloat() * 28f + 28f; "sakura" -> Random.nextFloat() * 10f + 9f; else -> Random.nextFloat() * 6.5f + 4f },
                alpha = Random.nextInt(130, 255), char = if (Random.nextBoolean()) "1" else "0"
            ))
        }
    }

    private fun updateParticles() {
        if (width == 0 || height == 0) return
        for (p in particles) {
            when (mode) {
                "snow" -> { p.y += p.speedY; p.x += p.speedX; if (p.y > height) { p.y = -12f; p.x = Random.nextFloat() * width } }
                "sakura" -> { p.y += p.speedY; p.x += p.speedX + sin(phase + p.y * 0.02f) * 1.8f; if (p.y > height || p.x > width + 24f) { p.y = -18f; p.x = Random.nextFloat() * width } }
                "matrix" -> { p.y += p.speedY; if (Random.nextInt(6) == 0) p.char = if (Random.nextBoolean()) "1" else "0"; if (p.y > height + 24f) { p.y = -24f; p.x = Random.nextFloat() * width } }
                "rain" -> {
                    p.y += p.speedY; p.x += p.speedX; if (p.x < 0f) p.x += width
                    if (p.y > height) {
                        if (Random.nextInt(2) == 0 && splashes.size < 36) splashes.add(Splash(p.x, height - 4f, 3f, 210))
                        p.y = -Random.nextFloat() * 70f; p.x = Random.nextFloat() * width
                    }
                }
                "fire", "cyber" -> { p.y += p.speedY; p.x += p.speedX; p.alpha -= 2; if (p.y < 0f || p.alpha <= 30) { p.y = height + 8f; p.x = Random.nextFloat() * width; p.alpha = Random.nextInt(180, 255) } }
                "stars" -> { p.alpha = (p.alpha + Random.nextInt(-26, 27)).coerceIn(50, 255) }
            }
        }
        val it = splashes.iterator()
        while (it.hasNext()) { val s = it.next(); s.radius += 2.8f; s.alpha -= 22; if (s.alpha <= 0) it.remove() }
    }

    private fun drawSubtleEdgeGlow(canvas: Canvas, glowColor: Int) {
        val w = width.toFloat(); val h = height.toFloat(); val edge = 26f
        glowPaint.shader = LinearGradient(0f, 0f, 0f, edge, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP); canvas.drawRect(0f, 0f, w, edge, glowPaint)
        glowPaint.shader = LinearGradient(0f, h, 0f, h - edge, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP); canvas.drawRect(0f, h - edge, w, h, glowPaint)
        glowPaint.shader = LinearGradient(0f, 0f, edge, 0f, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP); canvas.drawRect(0f, 0f, edge, h, glowPaint)
        glowPaint.shader = LinearGradient(w, 0f, w - edge, 0f, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP); canvas.drawRect(w - edge, 0f, w, h, glowPaint)
        glowPaint.shader = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (mode == "none") return
        val glowColor = when (mode) {
            "matrix" -> Color.argb(46, 0, 220, 80); "snow" -> Color.argb(42, 147, 220, 255); "rain" -> Color.argb(44, 59, 130, 246)
            "stars" -> Color.argb(42, 168, 85, 247); "fire" -> Color.argb(48, 249, 115, 22); "sakura" -> Color.argb(44, 244, 114, 182)
            "cyber" -> Color.argb(46, 6, 182, 212); "aurora" -> Color.argb(44, 16, 185, 129); else -> Color.TRANSPARENT
        }
        drawSubtleEdgeGlow(canvas, glowColor)
        if (mode == "aurora") {
            val shift = (sin(phase) * 0.5f + 0.5f) * width
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(shift - width * 0.6f, 0f, shift + width * 0.6f, height.toFloat(), intArrayOf(Color.argb(46, 16, 185, 129), Color.argb(42, 139, 92, 246), Color.argb(38, 6, 182, 212)), null, Shader.TileMode.MIRROR)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint); paint.shader = null; return
        }
        for (p in particles) {
            when (mode) {
                "snow" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 255, 255, 255); canvas.drawCircle(p.x, p.y, p.size, paint) }
                "sakura" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 249, 168, 212); canvas.drawOval(p.x, p.y, p.x + p.size, p.y + p.size * 0.65f, paint) }
                "matrix" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 34, 225, 105); paint.textSize = p.size; paint.typeface = Typeface.MONOSPACE; canvas.drawText(p.char, p.x, p.y, paint) }
                "stars" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 253, 224, 71); canvas.drawCircle(p.x, p.y, p.size, paint) }
                "rain" -> { paint.style = Paint.Style.STROKE; paint.color = Color.argb(p.alpha, 147, 197, 253); paint.strokeWidth = if (p.size > 40f) 3.5f else 2.2f; canvas.drawLine(p.x, p.y, p.x - 8f, p.y + p.size, paint) }
                "fire" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 251, 146, 60); canvas.drawCircle(p.x, p.y, p.size, paint) }
                "cyber" -> { paint.style = Paint.Style.FILL; paint.color = Color.argb(p.alpha, 34, 211, 238); canvas.drawRect(p.x, p.y, p.x + p.size, p.y + p.size, paint) }
            }
        }
        if (mode == "rain") {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.5f
            for (s in splashes) { paint.color = Color.argb(s.alpha, 191, 219, 254); canvas.drawArc(s.x - s.radius, s.y - s.radius * 0.55f, s.x + s.radius, s.y + s.radius * 0.55f, 180f, 180f, false, paint) }
        }
    }

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); running = false; animHandler.removeCallbacks(ticker) }
}
