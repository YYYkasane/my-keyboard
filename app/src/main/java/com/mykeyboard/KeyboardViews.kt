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
        if (w > 0 && h > 0 && effect != "none") spawn(w, h)
    }

    private fun spawn(w: Int, h: Int) {
        pts.clear()
        val n = when (effect) { "matrix" -> 28; "rain" -> 42; "snow" -> 38; "sakura" -> 22; "stars" -> 36; "fire" -> 30; else -> 0 }
        repeat(n) {
            val vy = when (effect) {
                "rain" -> 380f + Random.nextFloat() * 260f
                "matrix" -> 110f + Random.nextFloat() * 140f
                "snow" -> 35f + Random.nextFloat() * 55f
                "sakura" -> 45f + Random.nextFloat() * 50f
                "fire" -> -(55f + Random.nextFloat() * 90f)
                else -> 0f
            }
            val sz = when (effect) {
                "matrix" -> 24f + Random.nextFloat() * 10f
                "rain" -> 18f + Random.nextFloat() * 14f
                "snow" -> 3f + Random.nextFloat() * 5f
                "sakura" -> 7f + Random.nextFloat() * 6f
                "fire" -> 3f + Random.nextFloat() * 5f
                else -> 2f + Random.nextFloat() * 3.5f
            }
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
