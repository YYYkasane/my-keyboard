package com.mykeyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.random.Random

class MyKeyboardService : InputMethodService() {

    private var isRussian = true
    private var isCaps = false
    private var isSymbols = false
    private var showSettings = false
    private var paintMode = false
    private var selectedPaintColor = "#22C55E"

    private var pressAnim = "smooth"
    private var bgEffect = "none"
    private var fontStyle = "default"

    private lateinit var mainFrame: FrameLayout
    private lateinit var contentLayout: LinearLayout
    private lateinit var settingsPanel: LinearLayout
    private lateinit var keysContainer: LinearLayout
    private lateinit var effectView: EffectOverlayView

    private val handler = Handler(Looper.getMainLooper())
    private var deleteStartTime = 0L
    private var isDeleting = false

    private val deleteRunnable = object : Runnable {
        override fun run() {
            if (!isDeleting) return
            currentInputConnection?.deleteSurroundingText(1, 0)
            val elapsed = System.currentTimeMillis() - deleteStartTime
            val delay = when {
                elapsed < 1000L -> 300L
                elapsed < 2000L -> 150L
                elapsed < 3000L -> 80L
                else -> 40L
            }
            handler.postDelayed(this, delay)
        }
    }

    private val ruRows = listOf(
        listOf("й", "ц", "у", "к", "е", "н", "г", "ш", "щ", "з", "х"),
        listOf("ф", "ы", "в", "а", "п", "р", "о", "л", "д", "ж", "э"),
        listOf("⇧", "я", "ч", "с", "м", "и", "т", "ь", "б", "ю", "⌫")
    )

    private val enRows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫")
    )

    private val symRows = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"),
        listOf("*", "\"", "'", ":", ";", "!", "?", ",", ".", "⌫")
    )

    override fun onCreateInputView(): View {
        loadPrefs()

        mainFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#18181B"))
        }

        contentLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(10))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        contentLayout.addView(createTopBar())

        settingsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(Color.parseColor("#202024"))
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        contentLayout.addView(settingsPanel)

        keysContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        contentLayout.addView(keysContainer)

        effectView = EffectOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setEffect(bgEffect)
        }

        mainFrame.addView(contentLayout)
        mainFrame.addView(effectView)

        renderSettings()
        renderKeys()
        return mainFrame
    }

    private fun createTopBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(4))
        }

        val statusText = TextView(this).apply {
            text = "MyKeyboard"
            setTextColor(Color.parseColor("#A1A1AA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val settingsBtn = createChip("⚙️ Настройки", false) {
            showSettings = !showSettings
            if (!showSettings) paintMode = false
            settingsPanel.visibility = if (showSettings) View.VISIBLE else View.GONE
            renderSettings()
        }

        bar.addView(statusText)
        bar.addView(settingsBtn)
        return bar
    }

    private fun renderSettings() {
        settingsPanel.removeAllViews()
        if (!showSettings) return

        settingsPanel.addView(createSettingRow("Нажатие:", listOf(
            "Плавный" to "smooth",
            "Прыжок" to "bounce",
            "Вспышка" to "flash",
            "Выкл" to "none"
        ), pressAnim) {
            pressAnim = it
            savePref("pressAnim", it)
            renderSettings()
        })

        settingsPanel.addView(createSettingRow("Анимации:", listOf(
            "Снег" to "snow",
            "Матрица" to "matrix",
            "Звёзды" to "stars",
            "Дождь" to "rain",
            "Выкл" to "none"
        ), bgEffect) {
            bgEffect = it
            savePref("bgEffect", it)
            effectView.setEffect(it)
            renderSettings()
        })

        settingsPanel.addView(createSettingRow("Шрифт:", listOf(
            "Обычный" to "default",
            "Minecraft" to "minecraft",
            "Жирный" to "bold",
            "Курсив" to "italic",
            "Serif" to "serif"
        ), fontStyle) {
            fontStyle = it
            savePref("fontStyle", it)
            renderSettings()
            renderKeys()
        })

        val paintRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(2))
        }

        val paintToggle = createChip(if (paintMode) "🎨 Готово" else "🎨 Цвет кнопок", paintMode) {
            paintMode = !paintMode
            renderSettings()
        }
        paintRow.addView(paintToggle)

        if (paintMode) {
            val scroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
            }
            val colorsLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val palette = listOf(
                "Зелён." to "#22C55E",
                "Красн." to "#EF4444",
                "Синий" to "#3B82F6",
                "Фиол." to "#A855F7",
                "Жёлт." to "#EAB308",
                "Розов." to "#EC4899",
                "Оранж." to "#F97316",
                "Сброс" to "reset"
            )
            for ((name, hex) in palette) {
                val active = selectedPaintColor == hex
                colorsLayout.addView(createChip(name, active, if (hex != "reset") hex else null) {
                    selectedPaintColor = hex
                    renderSettings()
                })
            }
            scroll.addView(colorsLayout)
            paintRow.addView(scroll)
        }

        settingsPanel.addView(paintRow)

        if (paintMode) {
            val hint = TextView(this).apply {
                text = "Нажми на любую клавишу ниже, чтобы покрасить её"
                setTextColor(Color.parseColor("#FACC15"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(4), dp(2), dp(4), dp(2))
            }
            settingsPanel.addView(hint)
        }
    }

    private fun createSettingRow(
        title: String,
        options: List<Pair<String, String>>,
        current: String,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(2))
        }
        val label = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#D4D4D8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, dp(6), 0)
        }
        row.addView(label)

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val items = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        for ((name, value) in options) {
            items.addView(createChip(name, current == value) { onSelect(value) })
        }
        scroll.addView(items)
        row.addView(scroll)
        return row
    }

    private fun createChip(
        text: String,
        active: Boolean,
        customColor: String? = null,
        onClick: () -> Unit
    ): TextView {
        val bg = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            val colorStr = when {
                customColor != null -> customColor
                active -> "#3B82F6"
                else -> "#3F3F46"
            }
            setColor(Color.parseColor(colorStr))
            if (active && customColor != null) {
                setStroke(dp(2), Color.WHITE)
            }
        }
        return TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            background = bg
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(3), 0, dp(3), 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun renderKeys() {
        keysContainer.removeAllViews()
        val rows = when {
            isSymbols -> symRows
            isRussian -> ruRows
            else -> enRows
        }

        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(48)
                ).apply { setMargins(0, dp(3), 0, dp(3)) }
            }
            for (key in row) {
                val label = if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key
                val isSpecial = key == "⇧" || key == "⌫"
                val weight = if (isSpecial) 1.4f else 1f
                rowLayout.addView(createKeyButton(key, label, weight, isSpecial))
            }
            keysContainer.addView(rowLayout)
        }

        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply { setMargins(0, dp(3), 0, dp(3)) }
        }

        bottomRow.addView(createKeyButton("123", if (isSymbols) "АБВ" else "123", 1.5f, true))
        bottomRow.addView(createKeyButton("🌐", "🌐", 1.3f, true))
        bottomRow.addView(createKeyButton(" ", " ", 4.5f, false))
        bottomRow.addView(createKeyButton(".", ".", 1f, false))
        bottomRow.addView(createKeyButton("↵", "↵", 1.7f, true))

        keysContainer.addView(bottomRow)
    }

    private fun createKeyButton(
        keyId: String,
        label: String,
        weight: Float,
        isSpecial: Boolean
    ): Button {
        val savedColor = getKeyColor(keyId)
        val baseColor = savedColor ?: if (isSpecial) "#3F3F46" else "#27272A"

        val bg = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor(baseColor))
        }

        val btn = Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (fontStyle == "minecraft") 15f else 17f)
            gravity = Gravity.CENTER
            background = bg
            setPadding(0, 0, 0, 0)
            applyFontStyle(this)
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                weight
            ).apply { setMargins(dp(2), 0, dp(2), 0) }
        }

        btn.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    animateKeyDown(v)
                    if (paintMode) {
                        applyPaintToKey(keyId)
                        return@setOnTouchListener true
                    }
                    if (keyId == "⌫") {
                        isDeleting = true
                        deleteStartTime = System.currentTimeMillis()
                        currentInputConnection?.deleteSurroundingText(1, 0)
                        handler.removeCallbacks(deleteRunnable)
                        handler.postDelayed(deleteRunnable, 300L)
                    } else {
                        handleKey(keyId)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    animateKeyUp(v)
                    if (keyId == "⌫") {
                        isDeleting = false
                        handler.removeCallbacks(deleteRunnable)
                    }
                    true
                }
                else -> false
            }
        }
        return btn
    }

    private fun applyFontStyle(btn: Button) {
        btn.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        when (fontStyle) {
            "minecraft" -> {
                btn.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                btn.setShadowLayer(0.5f, 4f, 4f, Color.BLACK)
                btn.letterSpacing = 0.08f
            }
            "bold" -> {
                btn.typeface = Typeface.DEFAULT_BOLD
                btn.letterSpacing = 0f
            }
            "italic" -> {
                btn.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
                btn.letterSpacing = 0f
            }
            "serif" -> {
                btn.typeface = Typeface.SERIF
                btn.letterSpacing = 0f
            }
            else -> {
                btn.typeface = Typeface.DEFAULT
                btn.letterSpacing = 0f
            }
        }
    }

    private fun animateKeyDown(v: View) {
        when (pressAnim) {
            "smooth" -> v.animate().scaleX(0.90f).scaleY(0.90f).alpha(0.75f).setDuration(70).start()
            "bounce" -> v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(60).start()
            "flash" -> v.animate().alpha(0.35f).setDuration(40).start()
        }
    }

    private fun animateKeyUp(v: View) {
        when (pressAnim) {
            "smooth", "bounce", "flash" -> v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(120).start()
        }
    }

    private fun applyPaintToKey(keyId: String) {
        val prefs = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE).edit()
        if (selectedPaintColor == "reset") {
            prefs.remove("color_$keyId")
        } else {
            prefs.putString("color_$keyId", selectedPaintColor)
        }
        prefs.apply()
        renderKeys()
    }

    private fun getKeyColor(keyId: String): String? {
        return getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
            .getString("color_$keyId", null)
    }

    private fun handleKey(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "123" -> {
                isSymbols = !isSymbols
                renderKeys()
            }
            "🌐" -> {
                isSymbols = false
                isRussian = !isRussian
                renderKeys()
            }
            "↵" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
            "⇧" -> {
                isCaps = !isCaps
                renderKeys()
            }
            else -> {
                val text = if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key
                ic.commitText(text, 1)
                if (isCaps) {
                    isCaps = false
                    renderKeys()
                }
            }
        }
    }

    private fun loadPrefs() {
        val prefs = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
        pressAnim = prefs.getString("pressAnim", "smooth") ?: "smooth"
        bgEffect = prefs.getString("bgEffect", "none") ?: "none"
        fontStyle = prefs.getString("fontStyle", "default") ?: "default"
    }

    private fun savePref(key: String, value: String) {
        getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
            .edit().putString(key, value).apply()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private class Particle(
        var x: Float,
        var y: Float,
        var speedY: Float,
        var speedX: Float,
        var size: Float,
        var alpha: Int,
        var char: String
    )

    private class EffectOverlayView(context: Context) : View(context) {
        private var mode = "none"
        private val particles = mutableListOf<Particle>()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val animHandler = Handler(Looper.getMainLooper())
        private var running = false

        private val ticker = object : Runnable {
            override fun run() {
                if (!running || mode == "none") return
                updateParticles()
                invalidate()
                animHandler.postDelayed(this, 33L)
            }
        }

        init {
            isClickable = false
            isFocusable = false
        }

        fun setEffect(newMode: String) {
            mode = newMode
            particles.clear()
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
                initParticles()
            }
        }

        private fun initParticles() {
            val w = if (width > 0) width.toFloat() else 1000f
            val h = if (height > 0) height.toFloat() else 600f
            val count = when (mode) {
                "snow" -> 35
                "matrix" -> 28
                "stars" -> 30
                "rain" -> 40
                else -> 0
            }
            for (i in 0 until count) {
                particles.add(
                    Particle(
                        x = Random.nextFloat() * w,
                        y = Random.nextFloat() * h,
                        speedY = when (mode) {
                            "snow" -> Random.nextFloat() * 2.5f + 1.2f
                            "matrix" -> Random.nextFloat() * 5f + 4f
                            "rain" -> Random.nextFloat() * 12f + 10f
                            else -> 0f
                        },
                        speedX = if (mode == "snow") (Random.nextFloat() - 0.5f) * 1.2f else 0f,
                        size = when (mode) {
                            "snow" -> Random.nextFloat() * 5f + 3f
                            "matrix" -> Random.nextFloat() * 14f + 18f
                            "stars" -> Random.nextFloat() * 4f + 2f
                            else -> Random.nextFloat() * 12f + 12f
                        },
                        alpha = Random.nextInt(80, 220),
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
                        p.y += p.speedY
                        p.x += p.speedX
                        if (p.y > height) {
                            p.y = -10f
                            p.x = Random.nextFloat() * width
                        }
                    }
                    "matrix" -> {
                        p.y += p.speedY
                        if (Random.nextInt(10) == 0) p.char = if (Random.nextBoolean()) "1" else "0"
                        if (p.y > height + 20f) {
                            p.y = -20f
                            p.x = Random.nextFloat() * width
                        }
                    }
                    "rain" -> {
                        p.y += p.speedY
                        p.x -= 2f
                        if (p.y > height) {
                            p.y = -20f
                            p.x = Random.nextFloat() * width
                        }
                    }
                    "stars" -> {
                        p.alpha += Random.nextInt(-18, 19)
                        if (p.alpha < 40) p.alpha = 40
                        if (p.alpha > 230) p.alpha = 230
                    }
                }
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (mode == "none") return
            for (p in particles) {
                when (mode) {
                    "snow" -> {
                        paint.color = Color.argb(p.alpha, 255, 255, 255)
                        canvas.drawCircle(p.x, p.y, p.size, paint)
                    }
                    "matrix" -> {
                        paint.color = Color.argb(p.alpha, 34, 197, 94)
                        paint.textSize = p.size
                        paint.typeface = Typeface.MONOSPACE
                        canvas.drawText(p.char, p.x, p.y, paint)
                    }
                    "stars" -> {
                        paint.color = Color.argb(p.alpha, 250, 204, 21)
                        canvas.drawCircle(p.x, p.y, p.size, paint)
                    }
                    "rain" -> {
                        paint.color = Color.argb(p.alpha, 96, 165, 250)
                        paint.strokeWidth = 2.5f
                        canvas.drawLine(p.x, p.y, p.x - 4f, p.y + p.size, paint)
                    }
                }
            }
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            running = false
            animHandler.removeCallbacks(ticker)
        }
    }
}
