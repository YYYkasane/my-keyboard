package com.mykeyboard

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class MyKeyboardService : InputMethodService() {

    private var isRussian = true
    private var isCaps = false
    private var isSymbols = false
    private var screenMode = "keyboard"
    private var paintMode = false
    private var selectedPaintColor = Color.parseColor("#A855F7")

    private var pressAnim = "smooth"
    private var bgEffect = "none"
    private var fontStyle = "default"
    private var vibroMode = "medium"
    private var soundMode = "standard"

    private lateinit var rootFrame: KeyboardRootFrame
    private lateinit var keyboardContainer: LinearLayout
    private lateinit var keysContainer: LinearLayout
    private lateinit var paintBottomBar: LinearLayout
    private lateinit var settingsScreen: LinearLayout
    private lateinit var colorPickerScreen: LinearLayout
    private lateinit var effectView: EffectOverlayView

    private val activeButtons = mutableListOf<Pair<String, Button>>()
    private var toneGen: ToneGenerator? = null

    private val handler = Handler(Looper.getMainLooper())
    private var deleteStartTime = 0L
    private var isDeleting = false

    private val deleteRunnable = object : Runnable {
        override fun run() {
            if (!isDeleting) return
            currentInputConnection?.deleteSurroundingText(1, 0)
            triggerFeedback(null)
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

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        loadPrefs()
        try {
            toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 75)
        } catch (_: Exception) {
        }

        keyboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#18181B"))
            setPadding(dp(4), dp(4), dp(4), dp(10))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        keyboardContainer.addView(createTopBar())

        keysContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        keyboardContainer.addView(keysContainer)

        paintBottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(4), dp(6), dp(4), dp(2))
        }
        keyboardContainer.addView(paintBottomBar)

        effectView = EffectOverlayView(this).apply {
            setEffect(bgEffect)
        }

        settingsScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            setPadding(dp(12), dp(12), dp(12), dp(14))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        colorPickerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(14))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        rootFrame = KeyboardRootFrame(this, keyboardContainer, effectView).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addView(keyboardContainer)
            addView(effectView)
            addView(settingsScreen)
            addView(colorPickerScreen)
        }

        renderKeys()
        updateScreenVisibility()
        return rootFrame
    }

    private fun updateScreenVisibility() {
        keyboardContainer.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
        effectView.visibility = if (screenMode == "keyboard" && bgEffect != "none") View.VISIBLE else View.GONE
        settingsScreen.visibility = if (screenMode == "settings") View.VISIBLE else View.GONE
        colorPickerScreen.visibility = if (screenMode == "color") View.VISIBLE else View.GONE

        if (screenMode == "settings") renderSettingsScreen()
        if (screenMode == "color") renderColorPickerScreen()
        if (screenMode == "keyboard") updatePaintBar()
        rootFrame.requestLayout()
    }

    private fun createTopBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(dp(4), dp(2), dp(4), dp(4))
        }

        val settingsBtn = createChip("⚙️", false) {
            paintMode = false
            screenMode = "settings"
            updateScreenVisibility()
        }
        bar.addView(settingsBtn)
        return bar
    }

    private fun updatePaintBar() {
        paintBottomBar.removeAllViews()
        if (!paintMode) {
            paintBottomBar.visibility = View.GONE
            return
        }
        paintBottomBar.visibility = View.VISIBLE

        val preview = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(selectedPaintColor)
                setStroke(dp(2), Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                setMargins(dp(4), 0, dp(8), 0)
            }
        }

        val changeColorBtn = createActionButton("Цвет", "#27272A") {
            screenMode = "color"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
        }

        val doneBtn = createActionButton("Готово", "#22C55E") {
            paintMode = false
            updatePaintBar()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1.4f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
        }

        paintBottomBar.addView(preview)
        paintBottomBar.addView(changeColorBtn)
        paintBottomBar.addView(doneBtn)
    }

    private fun renderSettingsScreen() {
        settingsScreen.removeAllViews()

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(270)
            )
        }

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        list.addView(createSettingBlock("Анимация нажатия", listOf(
            "Плавный" to "smooth",
            "Пружина" to "bounce",
            "Вспышка" to "flash",
            "Пульс" to "pulse",
            "Выкл" to "none"
        ), pressAnim) {
            pressAnim = it
            savePref("pressAnim", it)
            renderSettingsScreen()
        })

        list.addView(createSettingBlock("Шрифт", listOf(
            "Обычный" to "default",
            "Minecraft" to "minecraft",
            "Жирный" to "bold",
            "Курсив" to "italic",
            "Serif" to "serif"
        ), fontStyle) {
            fontStyle = it
            savePref("fontStyle", it)
            renderKeys()
            renderSettingsScreen()
        })

        list.addView(createSettingBlock("Анимации", listOf(
            "Снег" to "snow",
            "Матрица" to "matrix",
            "Дождь" to "rain",
            "Звёзды" to "stars",
            "Искры" to "fire",
            "Выкл" to "none"
        ), bgEffect) {
            bgEffect = it
            savePref("bgEffect", it)
            effectView.setEffect(it)
            renderSettingsScreen()
        })

        list.addView(createSettingBlock("Вибрация", listOf(
            "Выкл" to "off",
            "Слабая" to "light",
            "Средняя" to "medium",
            "Сильная" to "strong"
        ), vibroMode) {
            vibroMode = it
            savePref("vibroMode", it)
            triggerFeedback(null)
            renderSettingsScreen()
        })

        list.addView(createSettingBlock("Звук", listOf(
            "Выкл" to "off",
            "Стандарт" to "standard",
            "Клик" to "click",
            "Мягкий" to "soft"
        ), soundMode) {
            soundMode = it
            savePref("soundMode", it)
            triggerFeedback(null)
            renderSettingsScreen()
        })

        val colorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
        }

        val openColorBtn = createActionButton("Выбрать цвет кнопок", "#27272A") {
            screenMode = "color"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1.4f).apply {
                setMargins(0, 0, dp(4), 0)
            }
        }

        val resetColorsBtn = createActionButton("Сбросить цвета", "#18181B") {
            clearAllKeyColors()
            renderKeys()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
        }

        colorRow.addView(openColorBtn)
        colorRow.addView(resetColorsBtn)
        list.addView(colorRow)

        scroll.addView(list)
        settingsScreen.addView(scroll)

        val closeBtn = createActionButton("Готово", "#2563EB") {
            screenMode = "keyboard"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply { setMargins(0, dp(10), 0, 0) }
        }
        settingsScreen.addView(closeBtn)
    }

    private fun renderColorPickerScreen() {
        colorPickerScreen.removeAllViews()

        val wheel = ColorWheelView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(235)
            )
            setInitialColor(selectedPaintColor)
        }

        val slider = BrightnessSliderView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(36)
            ).apply { setMargins(dp(16), dp(4), dp(16), dp(10)) }
        }

        wheel.onColorChanged = { color, pureHueSatColor ->
            selectedPaintColor = color
            slider.setBaseColor(pureHueSatColor)
        }

        slider.onBrightnessChanged = { brightness ->
            wheel.setBrightness(brightness)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val backBtn = createActionButton("Назад", "#27272A") {
            screenMode = "settings"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                setMargins(0, 0, dp(4), 0)
            }
        }

        val startPaintBtn = createActionButton("Красить клавиши", "#22C55E") {
            paintMode = true
            screenMode = "keyboard"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1.6f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
        }

        btnRow.addView(backBtn)
        btnRow.addView(startPaintBtn)

        colorPickerScreen.addView(wheel)
        colorPickerScreen.addView(slider)
        colorPickerScreen.addView(btnRow)
    }

    private fun createSettingBlock(
        title: String,
        options: List<Pair<String, String>>,
        current: String,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(6))
        }

        val label = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#A1A1AA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(2), 0, 0, dp(4))
        }
        block.addView(label)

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
        block.addView(scroll)
        return block
    }

    private fun createChip(
        text: String,
        active: Boolean,
        onClick: () -> Unit
    ): TextView {
        val bg = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor(if (active) "#2563EB" else "#27272A"))
        }
        return TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = bg
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, dp(6), 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun createActionButton(
        text: String,
        bgColor: String,
        onClick: () -> Unit
    ): Button {
        val bg = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(Color.parseColor(bgColor))
        }
        return Button(this).apply {
            this.text = text
            isAllCaps = false
            stateListAnimator = null
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = bg
            setOnClickListener { onClick() }
        }
    }

    private fun renderKeys() {
        keysContainer.removeAllViews()
        activeButtons.clear()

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
                val btn = createKeyButton(key, label, weight, isSpecial)
                activeButtons.add(key to btn)
                rowLayout.addView(btn)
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

        val symBtn = createKeyButton("123", if (isSymbols) "АБВ" else "123", 1.5f, true)
        val langBtn = createKeyButton("🌐", "🌐", 1.3f, true)
        val spaceBtn = createKeyButton(" ", " ", 4.5f, false)
        val dotBtn = createKeyButton(".", ".", 1f, false)
        val enterBtn = createKeyButton("↵", "↵", 1.7f, true)

        activeButtons.add("123" to symBtn)
        activeButtons.add("🌐" to langBtn)
        activeButtons.add(" " to spaceBtn)
        activeButtons.add("." to dotBtn)
        activeButtons.add("↵" to enterBtn)

        bottomRow.addView(symBtn)
        bottomRow.addView(langBtn)
        bottomRow.addView(spaceBtn)
        bottomRow.addView(dotBtn)
        bottomRow.addView(enterBtn)

        keysContainer.addView(bottomRow)
    }

    private fun updateLabelsOnly() {
        for ((keyId, btn) in activeButtons) {
            if (!isSymbols && keyId.length == 1 && keyId[0].isLetter()) {
                btn.text = if (isCaps) keyId.uppercase() else keyId
            }
        }
    }

    private fun createKeyButton(
        keyId: String,
        label: String,
        weight: Float,
        isSpecial: Boolean
    ): Button {
        val defaultColor = Color.parseColor(if (isSpecial) "#3F3F46" else "#27272A")
        val baseColor = getKeyColor(keyId) ?: defaultColor

        val bg = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(baseColor)
        }

        val btn = Button(this).apply {
            text = label
            isAllCaps = false
            stateListAnimator = null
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
                    triggerFeedback(v)
                    if (paintMode) {
                        saveKeyColor(keyId, selectedPaintColor)
                        bg.setColor(selectedPaintColor)
                        playPressEffect(v, bg, selectedPaintColor)
                        return@setOnTouchListener true
                    }
                    val currentBase = getKeyColor(keyId) ?: defaultColor
                    playPressEffect(v, bg, currentBase)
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

    private fun playPressEffect(v: View, bg: GradientDrawable, baseColor: Int) {
        if (pressAnim == "none") return

        val highlightColor = blendColors(baseColor, Color.WHITE, if (pressAnim == "flash") 0.55f else 0.25f)
        val colorAnim = ValueAnimator.ofArgb(highlightColor, baseColor).apply {
            duration = if (pressAnim == "flash") 260L else 200L
            addUpdateListener { anim ->
                bg.setColor(anim.animatedValue as Int)
            }
        }
        colorAnim.start()

        v.animate().cancel()
        when (pressAnim) {
            "smooth" -> {
                v.scaleX = 0.86f
                v.scaleY = 0.86f
                v.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(180L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            "bounce" -> {
                v.scaleX = 0.80f
                v.scaleY = 0.80f
                v.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(260L)
                    .setInterpolator(OvershootInterpolator(2.5f))
                    .start()
            }
            "pulse" -> {
                v.scaleX = 1.18f
                v.scaleY = 1.18f
                v.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(200L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
    }

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(c1) * inv + Color.red(c2) * ratio).toInt()
        val g = (Color.green(c1) * inv + Color.green(c2) * ratio).toInt()
        val b = (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt()
        return Color.rgb(r, g, b)
    }

    private fun triggerFeedback(v: View?) {
        if (vibroMode != "off") {
            val ms = when (vibroMode) {
                "light" -> 12L
                "strong" -> 42L
                else -> 24L
            }
            try {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val amp = when (vibroMode) {
                        "light" -> 70
                        "strong" -> 255
                        else -> 160
                    }
                    vibrator.vibrate(VibrationEffect.createOneShot(ms, amp))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(ms)
                }
            } catch (_: Exception) {
                v?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }

        if (soundMode != "off") {
            try {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                when (soundMode) {
                    "standard" -> am.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 1f)
                    "click" -> am.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                    "soft" -> toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 18)
                }
            } catch (_: Exception) {
            }
        }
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

    private fun saveKeyColor(keyId: String, color: Int) {
        getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
            .edit().putInt("key_int_$keyId", color).apply()
    }

    private fun getKeyColor(keyId: String): Int? {
        val prefs = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
        return if (prefs.contains("key_int_$keyId")) prefs.getInt("key_int_$keyId", 0) else null
    }

    private fun clearAllKeyColors() {
        val prefs = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for (k in prefs.all.keys) {
            if (k.startsWith("key_int_")) editor.remove(k)
        }
        editor.apply()
    }

    private fun handleKey(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "123" -> {
                isSymbols = !isSymbols
                handler.postDelayed({ renderKeys() }, 90L)
            }
            "🌐" -> {
                isSymbols = false
                isRussian = !isRussian
                handler.postDelayed({ renderKeys() }, 90L)
            }
            "↵" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
            "⇧" -> {
                isCaps = !isCaps
                updateLabelsOnly()
            }
            else -> {
                val text = if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key
                ic.commitText(text, 1)
                if (isCaps) {
                    isCaps = false
                    updateLabelsOnly()
                }
            }
        }
    }

    private fun loadPrefs() {
        val prefs = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
        pressAnim = prefs.getString("pressAnim", "smooth") ?: "smooth"
        bgEffect = prefs.getString("bgEffect", "none") ?: "none"
        fontStyle = prefs.getString("fontStyle", "default") ?: "default"
        vibroMode = prefs.getString("vibroMode", "medium") ?: "medium"
        soundMode = prefs.getString("soundMode", "standard") ?: "standard"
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

    private class KeyboardRootFrame(
        context: Context,
        private val kbView: View,
        private val overlayView: View
    ) : FrameLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            var maxW = MeasureSpec.getSize(widthMeasureSpec)
            var maxH = 0

            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child === overlayView || child.visibility == View.GONE) continue
                measureChildWithMargins(child, widthMeasureSpec, 0, heightMeasureSpec, 0)
                if (child.measuredWidth > maxW) maxW = child.measuredWidth
                if (child.measuredHeight > maxH) maxH = child.measuredHeight
            }

            if (overlayView.visibility != View.GONE && kbView.visibility != View.GONE) {
                overlayView.measure(
                    MeasureSpec.makeMeasureSpec(kbView.measuredWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(kbView.measuredHeight, MeasureSpec.EXACTLY)
                )
            }

            setMeasuredDimension(maxW, maxH)
        }
    }

    private class ColorWheelView(context: Context) : View(context) {
        private var hue = 275f
        private var sat = 0.65f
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

    private class BrightnessSliderView(context: Context) : View(context) {
        private var baseColor = Color.parseColor("#A855F7")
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

    private class Particle(
        var x: Float,
        var y: Float,
        var speedY: Float,
        var speedX: Float,
        var size: Float,
        var alpha: Int,
        var char: String
    )

    private class Splash(
        var x: Float,
        var y: Float,
        var radius: Float,
        var alpha: Int
    )

    private class EffectOverlayView(context: Context) : View(context) {
        private var mode = "none"
        private val particles = mutableListOf<Particle>()
        private val splashes = mutableListOf<Splash>()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val animHandler = Handler(Looper.getMainLooper())
        private var running = false

        private val ticker = object : Runnable {
            override fun run() {
                if (!running || mode == "none") return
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
                "snow" -> 42
                "matrix" -> 36
                "stars" -> 34
                "rain" -> 105
                "fire" -> 48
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
                            else -> 0f
                        },
                        speedX = when (mode) {
                            "snow" -> (Random.nextFloat() - 0.5f) * 1.4f
                            "rain" -> -4.5f
                            "fire" -> (Random.nextFloat() - 0.5f) * 2.2f
                            else -> 0f
                        },
                        size = when (mode) {
                            "snow" -> Random.nextFloat() * 5f + 3f
                            "matrix" -> Random.nextFloat() * 14f + 18f
                            "stars" -> Random.nextFloat() * 4f + 2f
                            "rain" -> Random.nextFloat() * 22f + 22f
                            else -> Random.nextFloat() * 4.5f + 2.5f
                        },
                        alpha = Random.nextInt(90, 240),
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
                        if (Random.nextInt(8) == 0) p.char = if (Random.nextBoolean()) "1" else "0"
                        if (p.y > height + 20f) {
                            p.y = -20f
                            p.x = Random.nextFloat() * width
                        }
                    }
                    "rain" -> {
                        p.y += p.speedY
                        p.x += p.speedX
                        if (p.x < 0f) p.x += width
                        if (p.y > height) {
                            if (Random.nextInt(3) == 0 && splashes.size < 25) {
                                splashes.add(Splash(p.x, height - 4f, 2f, 180))
                            }
                            p.y = -Random.nextFloat() * 60f
                            p.x = Random.nextFloat() * width
                        }
                    }
                    "fire" -> {
                        p.y += p.speedY
                        p.x += p.speedX
                        p.alpha -= 3
                        if (p.y < 0f || p.alpha <= 20) {
                            p.y = height + 6f
                            p.x = Random.nextFloat() * width
                            p.alpha = Random.nextInt(160, 250)
                        }
                    }
                    "stars" -> {
                        p.alpha += Random.nextInt(-20, 21)
                        if (p.alpha < 40) p.alpha = 40
                        if (p.alpha > 240) p.alpha = 240
                    }
                }
            }

            val it = splashes.iterator()
            while (it.hasNext()) {
                val s = it.next()
                s.radius += 2.2f
                s.alpha -= 24
                if (s.alpha <= 0) it.remove()
            }
        }

        private fun drawEdgeGlow(canvas: Canvas, glowColor: Int) {
            val w = width.toFloat()
            val h = height.toFloat()
            val edge = 64f

            glowPaint.shader = LinearGradient(0f, 0f, 0f, edge, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, edge, glowPaint)

            glowPaint.shader = LinearGradient(0f, h, 0f, h - edge, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, h - edge, w, h, glowPaint)

            glowPaint.shader = LinearGradient(0f, 0f, edge, 0f, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, edge, h, glowPaint)

            glowPaint.shader = LinearGradient(w, 0f, w - edge, 0f, glowColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(w - edge, 0f, w, h, glowPaint)

            glowPaint.shader = null
            glowPaint.style = Paint.Style.STROKE
            glowPaint.strokeWidth = 3f
            glowPaint.color = glowColor
            canvas.drawRect(1.5f, 1.5f, w - 1.5f, h - 1.5f, glowPaint)
            glowPaint.style = Paint.Style.FILL
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (mode == "none") return

            val glowColor = when (mode) {
                "matrix" -> Color.argb(145, 0, 200, 70)
                "snow" -> Color.argb(125, 125, 211, 252)
                "rain" -> Color.argb(140, 30, 64, 175)
                "stars" -> Color.argb(130, 126, 34, 206)
                "fire" -> Color.argb(150, 234, 88, 12)
                else -> Color.TRANSPARENT
            }
            drawEdgeGlow(canvas, glowColor)

            for (p in particles) {
                when (mode) {
                    "snow" -> {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(p.alpha, 255, 255, 255)
                        canvas.drawCircle(p.x, p.y, p.size, paint)
                    }
                    "matrix" -> {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(p.alpha, 34, 197, 94)
                        paint.textSize = p.size
                        paint.typeface = Typeface.MONOSPACE
                        canvas.drawText(p.char, p.x, p.y, paint)
                    }
                    "stars" -> {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(p.alpha, 250, 204, 21)
                        canvas.drawCircle(p.x, p.y, p.size, paint)
                    }
                    "rain" -> {
                        paint.style = Paint.Style.STROKE
                        paint.color = Color.argb(p.alpha, 147, 197, 253)
                        paint.strokeWidth = if (p.size > 34f) 3f else 1.8f
                        canvas.drawLine(p.x, p.y, p.x - 6f, p.y + p.size, paint)
                    }
                    "fire" -> {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(p.alpha, 251, 146, 60)
                        canvas.drawCircle(p.x, p.y, p.size, paint)
                    }
                }
            }

            if (mode == "rain") {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                for (s in splashes) {
                    paint.color = Color.argb(s.alpha, 191, 219, 254)
                    canvas.drawArc(
                        s.x - s.radius, s.y - s.radius * 0.5f,
                        s.x + s.radius, s.y + s.radius * 0.5f,
                        180f, 180f, false, paint
                    )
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
