package com.mykeyboard

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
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
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

class MyKeyboardService : InputMethodService() {

    private var isRussian = true
    private var isCaps = false
    private var isCapsLocked = false
    private var lastShiftTapTime = 0L
    private var isSymbols = false
    private var screenMode = "keyboard"
    private var paintMode = false
    private var selectedPaintColor = Color.parseColor("#D4AF37")

    private var pressAnim = "rainbow"
    private var waveEnabled = true
    private var wavePalette = "cyan_green"
    private var bgEffect = "none"
    private var fontStyle = "lux_light"
    private var vibroMode = "medium"
    private var soundMode = "standard"
    private var themeName = "vip_gold"
    private var autoCorrectEnabled = true

    private lateinit var rootFrame: KeyboardRootFrame
    private lateinit var bgPhotoView: BackgroundImageView
    private lateinit var keyboardContainer: LinearLayout
    private lateinit var suggestionContainer: LinearLayout
    private lateinit var keysContainer: LinearLayout
    private lateinit var paintBottomBar: LinearLayout
    private lateinit var settingsScreen: LinearLayout
    private lateinit var colorPickerScreen: LinearLayout
    private lateinit var effectView: EffectOverlayView
    private lateinit var touchFxView: TouchWaveAndSwipeView

    private val activeButtons = mutableListOf<Pair<String, Button>>()
    private var toneGen: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var deleteStartTime = 0L
    private var isDeleting = false

    private var swipeActive = false
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private val swipeBuffer = StringBuilder()

    private val deleteRunnable = object : Runnable {
        override fun run() {
            if (!isDeleting) return
            deleteSelectionOrChar()
            triggerFeedback(null)
            updateT9Bar()
            val elapsed = System.currentTimeMillis() - deleteStartTime
            val delay = when {
                elapsed < 500L -> 100L
                elapsed < 1000L -> 60L
                elapsed < 1500L -> 35L
                else -> 18L
            }
            handler.postDelayed(this, delay)
        }
    }

    private val numRow = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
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
        listOf("@", "#", "%", "_", "&", "-", "+", "(", ")", "/"),
        listOf("<", ">", "=", "*", "\"", "'", ":", ";", "!", "?", "⌫")
    )

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        loadPrefs()
        AutoCorrectEngine.loadUserDict(this)
        refreshThemeBackground()
        if (screenMode == "keyboard") {
            renderKeys()
            updateT9Bar()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { toneGen?.release() } catch (_: Exception) {}
    }

    override fun onCreateInputView(): View {
        loadPrefs()
        AutoCorrectEngine.loadUserDict(this)
        try { toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 75) } catch (_: Exception) {}

        bgPhotoView = BackgroundImageView(this)
        keyboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(10))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        keyboardContainer.addView(createTopBar())

        keysContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        keyboardContainer.addView(keysContainer)

        paintBottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(4), dp(8), dp(4), dp(2))
        }
        keyboardContainer.addView(paintBottomBar)

        effectView = EffectOverlayView(this).apply { setEffect(bgEffect) }
        touchFxView = TouchWaveAndSwipeView(this).apply { setWavePalette(wavePalette) }

        settingsScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(12), dp(12), dp(14))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        colorPickerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0A0A0F"))
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(14))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        rootFrame = KeyboardRootFrame(this, keyboardContainer, bgPhotoView, effectView, touchFxView).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(bgPhotoView)
            addView(keyboardContainer)
            addView(effectView)
            addView(touchFxView)
            addView(settingsScreen)
            addView(colorPickerScreen)
        }

        refreshThemeBackground()
        renderKeys()
        updateScreenVisibility()
        return rootFrame
    }

    private fun refreshThemeBackground() {
        val customFile = File(filesDir, "custom_bg.jpg")
        if (themeName == "custom" && customFile.exists()) {
            bgPhotoView.setImage(BitmapFactory.decodeFile(customFile.absolutePath))
            bgPhotoView.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
            keyboardContainer.setBackgroundColor(Color.argb(110, 0, 0, 0))
        } else {
            bgPhotoView.setImage(null)
            bgPhotoView.visibility = View.GONE
            val bgColors = when (themeName) {
                "vip_gold" -> intArrayOf(Color.parseColor("#0B0A0D"), Color.parseColor("#040406"))
                "cyber" -> intArrayOf(Color.parseColor("#110820"), Color.parseColor("#06030D"))
                "emerald" -> intArrayOf(Color.parseColor("#051510"), Color.parseColor("#020806"))
                "ruby" -> intArrayOf(Color.parseColor("#1A0509"), Color.parseColor("#0A0204"))
                "sapphire" -> intArrayOf(Color.parseColor("#050D1F"), Color.parseColor("#020611"))
                "amethyst" -> intArrayOf(Color.parseColor("#160724"), Color.parseColor("#090212"))
                "arctic" -> intArrayOf(Color.parseColor("#E2E8F0"), Color.parseColor("#CBD5E1"))
                "sunset" -> intArrayOf(Color.parseColor("#240B1A"), Color.parseColor("#120612"))
                "carbon" -> intArrayOf(Color.parseColor("#141416"), Color.parseColor("#09090B"))
                else -> intArrayOf(Color.parseColor("#111115"), Color.parseColor("#07070A"))
            }
            keyboardContainer.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, bgColors)
        }
    }

    private fun getThemeAccent(): Int = when (themeName) {
        "vip_gold" -> Color.parseColor("#E5C158")
        "cyber" -> Color.parseColor("#F472B6")
        "emerald" -> Color.parseColor("#10B981")
        "ruby" -> Color.parseColor("#F43F5E")
        "sapphire" -> Color.parseColor("#38BDF8")
        "amethyst" -> Color.parseColor("#C084FC")
        "arctic" -> Color.parseColor("#0284C7")
        "sunset" -> Color.parseColor("#FB923C")
        "carbon" -> Color.parseColor("#EF4444")
        else -> Color.parseColor("#60A5FA")
    }

    private fun updateScreenVisibility() {
        keyboardContainer.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
        bgPhotoView.visibility = if (screenMode == "keyboard" && themeName == "custom" && bgPhotoView.hasImage()) View.VISIBLE else View.GONE
        effectView.visibility = if (screenMode == "keyboard" && bgEffect != "none") View.VISIBLE else View.GONE
        touchFxView.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
        settingsScreen.visibility = if (screenMode == "settings") View.VISIBLE else View.GONE
        colorPickerScreen.visibility = if (screenMode == "color") View.VISIBLE else View.GONE

        if (screenMode == "settings") renderSettingsScreen()
        if (screenMode == "color") renderColorPickerScreen()
        if (screenMode == "keyboard") { refreshThemeBackground(); updatePaintBar() }
        rootFrame.requestLayout()
    }

    private fun createTopBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(5))
        }
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        suggestionContainer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        scroll.addView(suggestionContainer)
        bar.addView(scroll)
        bar.addView(createVipChip("✦ VIP", false) { paintMode = false; screenMode = "settings"; updateScreenVisibility() })
        return bar
    }

    private fun updateT9Bar(customList: List<String>? = null) {
        suggestionContainer.removeAllViews()
        if (!autoCorrectEnabled) return
        val current = getCurrentWord()
        val list = customList ?: AutoCorrectEngine.suggest(current, isRussian)
        if (customList == null && current.length >= 2 && list.isNotEmpty()) {
            suggestionContainer.addView(createVipChip("«$current»", false) {
                AutoCorrectEngine.learnWord(this, current)
                currentInputConnection?.commitText(" ", 1)
                updateT9Bar(emptyList())
            })
        }
        val autoTarget = if (customList == null) AutoCorrectEngine.autoCorrect(current, isRussian) else null
        for ((idx, s) in list.withIndex()) {
            val highlight = (idx == 0 && autoTarget != null && s == autoTarget)
            suggestionContainer.addView(createVipChip(s, highlight) { replaceCurrentWord(s) })
        }
    }

    private fun getCurrentWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(28, 0)?.toString() ?: return ""
        val sb = StringBuilder()
        for (i in before.length - 1 downTo 0) {
            val ch = before[i]
            if (ch.isLetter()) sb.append(ch) else break
        }
        return sb.reverse().toString()
    }

    private fun replaceCurrentWord(replacement: String) {
        val ic = currentInputConnection ?: return
        val word = getCurrentWord()
        val finalWord = if (word.isNotEmpty() && word[0].isUpperCase()) replacement.replaceFirstChar { it.uppercase() } else replacement
        if (word.isNotEmpty()) ic.deleteSurroundingText(word.length, 0)
        ic.commitText("$finalWord ", 1)
        updateT9Bar(emptyList())
    }

    private fun deleteSelectionOrChar() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) ic.commitText("", 1) else ic.deleteSurroundingText(1, 0)
    }

    private fun updatePaintBar() {
        paintBottomBar.removeAllViews()
        if (!paintMode) { paintBottomBar.visibility = View.GONE; return }
        paintBottomBar.visibility = View.VISIBLE
        val preview = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(selectedPaintColor); setStroke(dp(2), Color.WHITE) }
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { setMargins(dp(4), 0, dp(8), 0) }
        }
        val changeBtn = createVipActionButton("Цвет", Color.parseColor("#27272A"), Color.parseColor("#52525B")) { screenMode = "color"; updateScreenVisibility() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(3), 0, dp(3), 0) } }
        val doneBtn = createVipActionButton("Готово", Color.parseColor("#16A34A"), Color.parseColor("#4ADE80")) { paintMode = false; updatePaintBar() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1.5f).apply { setMargins(dp(3), 0, dp(3), 0) } }
        paintBottomBar.addView(preview); paintBottomBar.addView(changeBtn); paintBottomBar.addView(doneBtn)
    }

    private fun renderSettingsScreen() {
        settingsScreen.removeAllViews()
        val accent = getThemeAccent()
        settingsScreen.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#13131D"), Color.parseColor("#08080C"))
        )

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(10))
        }
        val title = TextView(this).apply {
            text = "✦ VIP STUDIO"; setTextColor(accent)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); letterSpacing = 0.14f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(title)
        header.addView(createVipChip("✕", false) { screenMode = "keyboard"; updateScreenVisibility() })
        settingsScreen.addView(header)

        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(335)) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        list.addView(createVipCard("🎨 Темы оформления", listOf(
            "VIP Золото" to "vip_gold", "Рубин" to "ruby", "Сапфир" to "sapphire",
            "Аметист" to "amethyst", "Изумруд" to "emerald", "Киберпанк" to "cyber",
            "Закат" to "sunset", "Карбон" to "carbon", "Арктика" to "arctic",
            "Обсидиан" to "vip_dark", "Своё фото" to "custom"
        ), themeName) {
            if (it == "custom") openGalleryPicker() else { themeName = it; savePref("theme", it); refreshThemeBackground(); renderKeys(); renderSettingsScreen() }
        })

        val photoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(8)) }
        photoRow.addView(createVipActionButton("🖼 Загрузить фото из галереи", Color.parseColor("#181824"), accent) { openGalleryPicker() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f) })
        list.addView(photoRow)

        list.addView(createVipCard("✍️ Дорогие шрифты (RU + EN)", listOf(
            "Люкс Light" to "lux_light", "Титаниум" to "titanium", "Vogue Serif" to "vogue",
            "Королевский" to "royal", "Минимал" to "minimal", "Нео-Гротеск" to "grotesk",
            "Премиум Italic" to "prem_italic", "Кибер Mono" to "mono", "Minecraft" to "minecraft", "Обычный" to "default"
        ), fontStyle) {
            fontStyle = it; savePref("fontStyle", it); renderKeys(); renderSettingsScreen()
        })

        list.addView(createVipCard("🌊 Волна Samsung (поверх эффектов)", listOf("Включена" to "on", "Выключена" to "off"), if (waveEnabled) "on" else "off") {
            waveEnabled = (it == "on"); savePref("waveEnabled", it); renderSettingsScreen()
        })

        list.addView(createVipCard("⚡ Эффект нажатия клавиш", listOf(
            "Радужный" to "rainbow", "Неон" to "neon", "Золото" to "gold", "Глитч" to "glitch",
            "Желе" to "jelly", "Переворот" to "flip", "Дрожь" to "shake", "Хлопок" to "pop",
            "Плавный" to "smooth", "Пружина" to "bounce", "Выкл" to "none"
        ), pressAnim) {
            pressAnim = it; savePref("pressAnim", it); renderSettingsScreen()
        })

        list.addView(createVipCard("🌈 Цвет волны и линии свайпа", listOf(
            "Голубо-зелёный" to "cyan_green", "Неон-розовый" to "pink_purple",
            "Золото" to "gold_orange", "Океан" to "ocean", "Закат" to "sunset",
            "Радуга" to "rainbow", "Белый" to "white"
        ), wavePalette) {
            wavePalette = it; savePref("wavePalette", it); touchFxView.setWavePalette(it); renderSettingsScreen()
        })

        list.addView(createVipCard("✨ Анимации фона", listOf("Снег" to "snow", "Матрица" to "matrix", "Дождь" to "rain", "Сакура" to "sakura", "Аврора" to "aurora", "Кибер" to "cyber", "Звёзды" to "stars", "Искры" to "fire", "Выкл" to "none"), bgEffect) {
            bgEffect = it; savePref("bgEffect", it); effectView.setEffect(it); renderSettingsScreen()
        })

        list.addView(createVipCard("🧠 Т9 и Автоисправление", listOf("Включено" to "on", "Выключено" to "off"), if (autoCorrectEnabled) "on" else "off") {
            autoCorrectEnabled = (it == "on"); savePref("autoCorrect", it); renderSettingsScreen()
        })

        list.addView(createVipCard("📳 Вибрация", listOf("Выкл" to "off", "Слабая" to "light", "Средняя" to "medium", "Сильная" to "strong"), vibroMode) {
            vibroMode = it; savePref("vibroMode", it); triggerFeedback(settingsScreen); renderSettingsScreen()
        })

        list.addView(createVipCard("🔊 Звук", listOf("Выкл" to "off", "Стандарт" to "standard", "Клик" to "click", "Мягкий" to "soft"), soundMode) {
            soundMode = it; savePref("soundMode", it); triggerFeedback(settingsScreen); renderSettingsScreen()
        })

        val colorRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, dp(6)) }
        colorRow.addView(createVipActionButton("🎨 Красить кнопки", Color.parseColor("#181824"), accent) { screenMode = "color"; updateScreenVisibility() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1.4f).apply { setMargins(0, 0, dp(4), 0) } })
        colorRow.addView(createVipActionButton("Сбросить", Color.parseColor("#14141C"), Color.parseColor("#3F3F46")) { clearAllKeyColors(); renderKeys() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(4), 0, 0, 0) } })
        list.addView(colorRow)

        scroll.addView(list)
        settingsScreen.addView(scroll)
        settingsScreen.addView(createVipActionButton("Готово", accent, Color.WHITE) { screenMode = "keyboard"; updateScreenVisibility() }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)).apply { setMargins(0, dp(8), 0, 0) } })
    }

    private fun openGalleryPicker() {
        startActivity(Intent(this, ThemePickerActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
    }

    private fun renderColorPickerScreen() {
        colorPickerScreen.removeAllViews()
        val wheel = ColorWheelView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(250)); setInitialColor(selectedPaintColor) }
        val slider = BrightnessSliderView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)).apply { setMargins(dp(16), dp(4), dp(16), dp(12)) } }
        wheel.onColorChanged = { color, pure -> selectedPaintColor = color; slider.setBaseColor(pure) }
        slider.onBrightnessChanged = { wheel.setBrightness(it) }
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(createVipActionButton("Назад", Color.parseColor("#18181B"), Color.parseColor("#3F3F46")) { screenMode = "settings"; updateScreenVisibility() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply { setMargins(0, 0, dp(4), 0) } })
        btnRow.addView(createVipActionButton("Красить клавиши", Color.parseColor("#16A34A"), Color.parseColor("#4ADE80")) { paintMode = true; screenMode = "keyboard"; updateScreenVisibility() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(46), 1.6f).apply { setMargins(dp(4), 0, 0, 0) } })
        colorPickerScreen.addView(wheel); colorPickerScreen.addView(slider); colorPickerScreen.addView(btnRow)
    }

    private fun createVipCard(title: String, options: List<Pair<String, String>>, current: String, onSelect: (String) -> Unit): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#1A1A26"), Color.parseColor("#111119"))).apply {
                cornerRadius = dp(16).toFloat(); setStroke(dp(1), Color.parseColor("#2E2E40"))
            }
            setPadding(dp(12), dp(9), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(8)) }
        }
        card.addView(TextView(this).apply { text = title; setTextColor(Color.parseColor("#F4F4F5")); typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f); setPadding(dp(2), 0, 0, dp(7)) })
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val items = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((name, value) in options) items.addView(createVipChip(name, current == value) { onSelect(value) })
        scroll.addView(items); card.addView(scroll)
        return card
    }

    private fun createVipChip(text: String, active: Boolean, onClick: () -> Unit): TextView {
        val accent = getThemeAccent()
        return TextView(this).apply {
            this.text = text
            setTextColor(if (active && themeName == "vip_gold") Color.BLACK else Color.WHITE)
            typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                if (active) { setColor(accent); setStroke(dp(1), Color.WHITE) } else { setColor(Color.parseColor("#222230")); setStroke(dp(1), Color.parseColor("#38384D")) }
            }
            setPadding(dp(13), dp(7), dp(13), dp(7))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, dp(6), 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun createVipActionButton(text: String, bgColor: Int, strokeColor: Int, onClick: () -> Unit): Button = Button(this).apply {
        this.text = text; isAllCaps = false; stateListAnimator = null; typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (bgColor == Color.parseColor("#E5C158")) Color.BLACK else Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(bgColor); setStroke(dp(1), strokeColor) }
        setOnClickListener { onClick() }
    }

    private fun renderKeys() {
        keysContainer.removeAllViews()
        activeButtons.clear()

        if (!isSymbols) {
            val numLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply { setMargins(0, dp(1), 0, dp(2)) }
            }
            for (n in numRow) {
                val btn = createKeyButton(n, n, 1f, false, true)
                activeButtons.add(n to btn); numLayout.addView(btn)
            }
            keysContainer.addView(numLayout)
        }

        val rows = when { isSymbols -> symRows; isRussian -> ruRows; else -> enRows }
        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(68)).apply { setMargins(0, dp(1), 0, dp(1)) }
            }
            for (key in row) {
                val display = when {
                    key == "⇧" -> if (isCapsLocked) "⇪" else if (isCaps) "⬆" else "⇧"
                    key.length == 1 && !isSymbols -> if (isCaps) key.uppercase() else key
                    else -> key
                }
                val isSpec = key == "⇧" || key == "⌫"
                val btn = createKeyButton(key, display, if (isSpec) 1.05f else 1f, isSpec, false)
                activeButtons.add(key to btn); rowLayout.addView(btn)
            }
            keysContainer.addView(rowLayout)
        }

        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(62)).apply { setMargins(0, dp(2), 0, dp(2)) }
        }
        val bItems = listOf(
            Triple("123", if (isSymbols) "АБВ" else "123", 1.2f to true),
            Triple("🌐", "🌐", 1.0f to true),
            Triple(",", ",", 0.9f to false),
            Triple(" ", if (isRussian) "Русский ⇄" else "English ⇄", 3.8f to false),
            Triple(".", ".", 0.9f to false),
            Triple("↵", "↵", 1.4f to true)
        )
        for ((id, lbl, wf) in bItems) {
            val btn = createKeyButton(id, lbl, wf.first, wf.second, false)
            activeButtons.add(id to btn); bottomRow.addView(btn)
        }
        keysContainer.addView(bottomRow)
    }

    private fun updateLabelsOnly() {
        for ((keyId, btn) in activeButtons) {
            if (keyId == "⇧") btn.text = if (isCapsLocked) "⇪" else if (isCaps) "⬆" else "⇧"
            else if (!isSymbols && keyId.length == 1 && keyId[0].isLetter()) btn.text = if (isCaps) keyId.uppercase() else keyId
        }
    }

    private fun findLetterAt(rootX: Float, rootY: Float): String? {
        val loc = IntArray(2); val rootLoc = IntArray(2)
        rootFrame.getLocationOnScreen(rootLoc)
        for ((keyId, btn) in activeButtons) {
            if (keyId.length != 1 || !keyId[0].isLetter()) continue
            btn.getLocationOnScreen(loc)
            val bx = (loc[0] - rootLoc[0]).toFloat(); val by = (loc[1] - rootLoc[1]).toFloat()
            if (rootX >= bx && rootX <= bx + btn.width && rootY >= by && rootY <= by + btn.height) return keyId
        }
        return null
    }

    private fun toRootCoords(v: View, x: Float, y: Float): Pair<Float, Float> {
        val vLoc = IntArray(2); val rLoc = IntArray(2)
        v.getLocationOnScreen(vLoc); rootFrame.getLocationOnScreen(rLoc)
        return (vLoc[0] - rLoc[0] + x) to (vLoc[1] - rLoc[1] + y)
    }

    private fun getDefaultKeyColors(isSpecial: Boolean): Triple<Int, Int, Int> {
        if (themeName == "custom") {
            return Triple(
                if (isSpecial) Color.argb(185, 52, 52, 64) else Color.argb(160, 24, 24, 32),
                if (isSpecial) Color.argb(185, 34, 34, 44) else Color.argb(160, 14, 14, 20),
                Color.argb(105, 255, 255, 255)
            )
        }
        return when (themeName) {
            "vip_gold" -> Triple(Color.parseColor(if (isSpecial) "#2B2518" else "#222128"), Color.parseColor(if (isSpecial) "#18140C" else "#121216"), Color.parseColor(if (isSpecial) "#B8963B" else "#383326"))
            "cyber" -> Triple(Color.parseColor(if (isSpecial) "#35164D" else "#231533"), Color.parseColor(if (isSpecial) "#1E0B2E" else "#130B1D"), Color.parseColor(if (isSpecial) "#F472B6" else "#472466"))
            "emerald" -> Triple(Color.parseColor(if (isSpecial) "#113D2E" else "#0F2920"), Color.parseColor(if (isSpecial) "#082118" else "#081712"), Color.parseColor(if (isSpecial) "#10B981" else "#1E4D3B"))
            "ruby" -> Triple(Color.parseColor(if (isSpecial) "#4C0D19" else "#2D0B12"), Color.parseColor(if (isSpecial) "#2B060D" else "#190509"), Color.parseColor(if (isSpecial) "#F43F5E" else "#5C1624"))
            "sapphire" -> Triple(Color.parseColor(if (isSpecial) "#0E2A4D" else "#0B1D36"), Color.parseColor(if (isSpecial) "#07182E" else "#061121"), Color.parseColor(if (isSpecial) "#38BDF8" else "#1E3A5F"))
            "amethyst" -> Triple(Color.parseColor(if (isSpecial) "#3B1359" else "#250E38"), Color.parseColor(if (isSpecial) "#210933" else "#140721"), Color.parseColor(if (isSpecial) "#C084FC" else "#4C1D70"))
            "arctic" -> Triple(Color.parseColor(if (isSpecial) "#CBD5E1" else "#FFFFFF"), Color.parseColor(if (isSpecial) "#94A3B8" else "#F1F5F9"), Color.parseColor("#94A3B8"))
            "sunset" -> Triple(Color.parseColor(if (isSpecial) "#4D1D2B" else "#331424"), Color.parseColor(if (isSpecial) "#2E0E18" else "#1D0A14"), Color.parseColor(if (isSpecial) "#FB923C" else "#6B243B"))
            "carbon" -> Triple(Color.parseColor(if (isSpecial) "#2A2A2E" else "#1E1E22"), Color.parseColor(if (isSpecial) "#18181B" else "#121215"), Color.parseColor(if (isSpecial) "#EF4444" else "#323238"))
            else -> Triple(Color.parseColor(if (isSpecial) "#34343F" else "#25252E"), Color.parseColor(if (isSpecial) "#212129" else "#16161C"), Color.parseColor("#40404D"))
        }
    }

    private fun createKeyButton(keyId: String, label: String, weight: Float, isSpecial: Boolean, isNumberRow: Boolean): Button {
        val (defTop, defBot, defStroke) = getDefaultKeyColors(isSpecial)
        val saved = getKeyColor(keyId)
        val topColor = saved ?: defTop
        val botColor = if (saved != null) blendColors(saved, Color.BLACK, 0.25f) else defBot

        val bg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(topColor, botColor)).apply {
            cornerRadius = dp(8).toFloat(); setStroke(1, defStroke)
        }

        val textColor = when {
            keyId == " " -> if (themeName == "arctic") Color.parseColor("#475569") else Color.parseColor("#A1A1AA")
            themeName == "arctic" && saved == null -> Color.parseColor("#0F172A")
            else -> Color.WHITE
        }

        val btn = Button(this).apply {
            text = label; isAllCaps = false; stateListAnimator = null; isHapticFeedbackEnabled = true
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, when { keyId == " " -> 14f; isNumberRow -> 18f; fontStyle == "minecraft" -> 19f; else -> 23f })
            gravity = Gravity.CENTER; background = bg; setPadding(0, 0, 0, 0)
            applyVisualFont(this)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply { setMargins(1, 0, 1, 0) }
        }

        val isLetterKey = !isSymbols && keyId.length == 1 && keyId[0].isLetter()
        var spaceDownX = 0f; var spaceSwiped = false

        btn.setOnTouchListener { v, event ->
            val (rx, ry) = toRootCoords(v, event.x, event.y)

            if (keyId == " " && !paintMode) {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        spaceDownX = event.x; spaceSwiped = false
                        val cur = getKeyColor(keyId) ?: defTop
                        playPressEffect(v, bg, cur, if (getKeyColor(keyId) != null) blendColors(cur, Color.BLACK, 0.25f) else defBot, defStroke, rx, ry)
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!spaceSwiped && abs(event.x - spaceDownX) > dp(38)) {
                            spaceSwiped = true; triggerFeedback(v); isSymbols = false; isRussian = !isRussian; renderKeys()
                        }
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_UP -> { if (!spaceSwiped) { triggerFeedback(v); handleKey(" ") }; return@setOnTouchListener true }
                    else -> return@setOnTouchListener true
                }
            }

            if (isLetterKey && !paintMode) {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        swipeActive = false; swipeStartX = rx; swipeStartY = ry
                        swipeBuffer.clear(); swipeBuffer.append(keyId)
                        triggerFeedback(v)
                        val curTop = getKeyColor(keyId) ?: defTop
                        val curBot = if (getKeyColor(keyId) != null) blendColors(curTop, Color.BLACK, 0.25f) else defBot
                        playPressEffect(v, bg, curTop, curBot, defStroke, rx, ry)
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!swipeActive && hypot(rx - swipeStartX, ry - swipeStartY) > dp(24)) {
                            swipeActive = true
                            touchFxView.startTrail(swipeStartX, swipeStartY)
                        }
                        if (swipeActive) {
                            touchFxView.addTrailPoint(rx, ry)
                            val ch = findLetterAt(rx, ry)
                            if (ch != null && (swipeBuffer.isEmpty() || swipeBuffer.last().toString() != ch)) swipeBuffer.append(ch)
                        }
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (swipeActive) {
                            touchFxView.clearTrail()
                            swipeActive = false
                            val matches = AutoCorrectEngine.matchSwipe(swipeBuffer.toString(), isRussian)
                            if (matches.isNotEmpty()) {
                                val ic = currentInputConnection
                                val before = ic?.getTextBeforeCursor(1, 0)?.toString() ?: ""
                                val prefix = if (before.isNotEmpty() && !before[0].isWhitespace()) " " else ""
                                val wordOut = if (isCaps) matches[0].replaceFirstChar { it.uppercase() } else matches[0]
                                ic?.commitText("$prefix$wordOut ", 1)
                                if (isCaps && !isCapsLocked) { isCaps = false; updateLabelsOnly() }
                                updateT9Bar(matches.drop(1))
                            }
                        } else {
                            handleKey(keyId)
                        }
                        return@setOnTouchListener true
                    }
                }
            }

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    triggerFeedback(v)
                    if (paintMode) {
                        saveKeyColor(keyId, selectedPaintColor)
                        val dark = blendColors(selectedPaintColor, Color.BLACK, 0.25f)
                        bg.colors = intArrayOf(selectedPaintColor, dark)
                        playPressEffect(v, bg, selectedPaintColor, dark, defStroke, rx, ry)
                        return@setOnTouchListener true
                    }
                    val curTop = getKeyColor(keyId) ?: defTop
                    val curBot = if (getKeyColor(keyId) != null) blendColors(curTop, Color.BLACK, 0.25f) else defBot
                    playPressEffect(v, bg, curTop, curBot, defStroke, rx, ry)
                    if (keyId == "⌫") {
                        isDeleting = true; deleteStartTime = System.currentTimeMillis()
                        deleteSelectionOrChar(); updateT9Bar()
                        handler.removeCallbacks(deleteRunnable); handler.postDelayed(deleteRunnable, 100L)
                    } else handleKey(keyId)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (keyId == "⌫") { isDeleting = false; handler.removeCallbacks(deleteRunnable) }
                    true
                }
                else -> false
            }
        }
        return btn
    }

    private fun playPressEffect(v: View, bg: GradientDrawable, baseTop: Int, baseBot: Int, baseStroke: Int, rx: Float, ry: Float) {
        if (waveEnabled) touchFxView.triggerWave(rx, ry)
        if (pressAnim == "none") return

        when (pressAnim) {
            "rainbow" -> ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 420L
                addUpdateListener { a ->
                    val r = Color.HSVToColor(floatArrayOf(a.animatedValue as Float, 0.9f, 1f))
                    bg.colors = intArrayOf(r, blendColors(r, Color.BLACK, 0.2f)); bg.setStroke(dp(2), Color.WHITE)
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(1, baseStroke) }
                })
            }.start()
            "neon", "gold" -> {
                val c0 = if (pressAnim == "gold") Color.parseColor("#FACC15") else getThemeAccent()
                ValueAnimator.ofArgb(c0, baseTop).apply {
                    duration = 320L
                    addUpdateListener { a -> val c = a.animatedValue as Int; bg.colors = intArrayOf(c, blendColors(c, Color.BLACK, 0.25f)); bg.setStroke(dp(2), c0) }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(1, baseStroke) }
                    })
                }.start()
            }
            "glitch" -> {
                bg.colors = intArrayOf(Color.CYAN, Color.MAGENTA); bg.setStroke(dp(2), Color.WHITE)
                handler.postDelayed({ bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(1, baseStroke) }, 140L)
            }
            else -> {
                val hi = blendColors(baseTop, Color.WHITE, 0.32f)
                ValueAnimator.ofArgb(hi, baseTop).apply {
                    duration = 220L
                    addUpdateListener { bg.colors = intArrayOf(it.animatedValue as Int, baseBot) }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot) }
                    })
                }.start()
            }
        }

        v.animate().cancel(); v.rotation = 0f; v.rotationY = 0f; v.translationX = 0f
        when (pressAnim) {
            "smooth", "rainbow", "neon", "gold" -> { v.scaleX = 0.84f; v.scaleY = 0.84f; v.animate().scaleX(1f).scaleY(1f).setDuration(200L).setInterpolator(DecelerateInterpolator()).start() }
            "bounce" -> { v.scaleX = 0.74f; v.scaleY = 0.74f; v.animate().scaleX(1f).scaleY(1f).setDuration(280L).setInterpolator(OvershootInterpolator(3f)).start() }
            "jelly" -> { v.scaleX = 1.30f; v.scaleY = 0.72f; v.animate().scaleX(1f).scaleY(1f).setDuration(300L).setInterpolator(OvershootInterpolator(3.5f)).start() }
            "flip" -> { v.rotationY = -70f; v.animate().rotationY(0f).setDuration(260L).setInterpolator(DecelerateInterpolator()).start() }
            "shake", "glitch" -> { v.translationX = dp(6).toFloat(); v.animate().translationX(0f).setDuration(170L).setInterpolator(OvershootInterpolator(6f)).start() }
            "pop" -> { v.scaleX = 1.36f; v.scaleY = 1.36f; v.alpha = 0.55f; v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220L).setInterpolator(DecelerateInterpolator()).start() }
        }
    }

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        return Color.argb(Color.alpha(c1), (Color.red(c1) * inv + Color.red(c2) * ratio).toInt(), (Color.green(c1) * inv + Color.green(c2) * ratio).toInt(), (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt())
    }

    private fun triggerFeedback(v: View?) {
        if (vibroMode != "off") {
            val ms = when (vibroMode) { "light" -> 18L; "strong" -> 50L; else -> 30L }
            val amp = when (vibroMode) { "light" -> 120; "strong" -> 255; else -> 200 }
            var vibrated = false
            try {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
                if (vib.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        vib.vibrate(VibrationEffect.createOneShot(ms, amp), VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_TOUCH).build())
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        @Suppress("DEPRECATION")
                        vib.vibrate(VibrationEffect.createOneShot(ms, amp), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                    } else {
                        @Suppress("DEPRECATION") vib.vibrate(ms)
                    }
                    vibrated = true
                }
            } catch (_: Exception) {}
            if (!vibrated) v?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
        }
        if (soundMode != "off") {
            try {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                when (soundMode) {
                    "standard" -> am.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 1f)
                    "click" -> am.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f)
                    "soft" -> toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 18)
                }
            } catch (_: Exception) {}
        }
    }

    private fun applyVisualFont(btn: Button) {
        btn.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        btn.letterSpacing = 0f
        btn.paint.textSkewX = 0f
        when (fontStyle) {
            "lux_light" -> { btn.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL); btn.letterSpacing = 0.06f }
            "titanium" -> { btn.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); btn.letterSpacing = 0.04f }
            "vogue" -> { btn.typeface = Typeface.SERIF; btn.letterSpacing = 0.05f }
            "royal" -> { btn.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); btn.setShadowLayer(6f, 0f, 2f, Color.argb(140, 212, 175, 55)) }
            "minimal" -> { btn.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL); btn.letterSpacing = 0.08f }
            "grotesk" -> { btn.typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL); btn.letterSpacing = 0.03f }
            "prem_italic" -> { btn.typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC); btn.letterSpacing = 0.04f }
            "mono" -> { btn.typeface = Typeface.MONOSPACE }
            "minecraft" -> { btn.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); btn.setShadowLayer(0.5f, 5f, 5f, Color.BLACK); btn.letterSpacing = 0.08f }
            else -> btn.typeface = Typeface.DEFAULT
        }
    }

    private fun saveKeyColor(keyId: String, color: Int) = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE).edit().putInt("key_int_$keyId", color).apply()
    private fun getKeyColor(keyId: String): Int? = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE).let { if (it.contains("key_int_$keyId")) it.getInt("key_int_$keyId", 0) else null }
    private fun clearAllKeyColors() {
        val prefs = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE); val ed = prefs.edit()
        for (k in prefs.all.keys) if (k.startsWith("key_int_")) ed.remove(k)
        ed.apply()
    }

    private fun handleKey(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "123" -> { isSymbols = !isSymbols; handler.postDelayed({ renderKeys() }, 90L) }
            "🌐" -> { isSymbols = false; isRussian = !isRussian; handler.postDelayed({ renderKeys() }, 90L) }
            " " -> {
                if (autoCorrectEnabled) {
                    val fixed = AutoCorrectEngine.autoCorrect(getCurrentWord(), isRussian)
                    if (fixed != null) { replaceCurrentWord(fixed); return }
                }
                ic.commitText(" ", 1); updateT9Bar()
            }
            "↵" -> { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)); updateT9Bar() }
            "⇧" -> {
                val now = System.currentTimeMillis()
                if (isCapsLocked) { isCapsLocked = false; isCaps = false }
                else if (isCaps && (now - lastShiftTapTime) < 400L) { isCapsLocked = true; isCaps = true }
                else isCaps = !isCaps
                lastShiftTapTime = now
                updateLabelsOnly()
            }
            else -> {
                val raw = if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key
                ic.commitText(raw, 1)
                if (isCaps && !isCapsLocked) { isCaps = false; updateLabelsOnly() }
                updateT9Bar()
            }
        }
    }

    private fun loadPrefs() {
        val p = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
        pressAnim = p.getString("pressAnim", "rainbow") ?: "rainbow"
        waveEnabled = (p.getString("waveEnabled", "on") ?: "on") == "on"
        wavePalette = p.getString("wavePalette", "cyan_green") ?: "cyan_green"
        bgEffect = p.getString("bgEffect", "none") ?: "none"
        fontStyle = p.getString("fontStyle", "lux_light") ?: "lux_light"
        vibroMode = p.getString("vibroMode", "medium") ?: "medium"
        soundMode = p.getString("soundMode", "standard") ?: "standard"
        themeName = p.getString("theme", "vip_gold") ?: "vip_gold"
        autoCorrectEnabled = (p.getString("autoCorrect", "on") ?: "on") == "on"
    }

    private fun savePref(key: String, value: String) = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE).edit().putString(key, value).apply()
    private fun dp(value: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
