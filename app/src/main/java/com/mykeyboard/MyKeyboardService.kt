package com.mykeyboard

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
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
import android.view.textservice.SentenceSuggestionsInfo
import android.view.textservice.SpellCheckerSession
import android.view.textservice.SuggestionsInfo
import android.view.textservice.TextInfo
import android.view.textservice.TextServicesManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.util.Locale
import kotlin.math.abs

class MyKeyboardService : InputMethodService(), SpellCheckerSession.SpellCheckerSessionListener {

    private var isRussian = true
    private var isCaps = false
    private var isCapsLocked = false
    private var lastShiftTapTime = 0L
    private var isSymbols = false
    private var screenMode = "keyboard"
    private var paintMode = false
    private var selectedPaintColor = Color.parseColor("#D4AF37")

    private var pressAnim = "rainbow"
    private var bgEffect = "none"
    private var fontStyle = "default"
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

    private val activeButtons = mutableListOf<Pair<String, Button>>()
    private var toneGen: ToneGenerator? = null
    private var spellSession: SpellCheckerSession? = null
    private var lastCheckedWord = ""
    private var lastSpellSuggestions = listOf<String>()
    private var lastWordLooksTypo = false

    private val handler = Handler(Looper.getMainLooper())
    private var deleteStartTime = 0L
    private var isDeleting = false

    private val deleteRunnable = object : Runnable {
        override fun run() {
            if (!isDeleting) return
            deleteSelectionOrChar()
            triggerFeedback(null)
            requestSpellCheck()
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
        listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"),
        listOf("*", "\"", "'", ":", ";", "!", "?", ",", ".", "⌫")
    )

    private val directTypos = mapOf(
        "привте" to "привет", "привеи" to "привет", "превет" to "привет", "привт" to "привет",
        "спс" to "спасибо", "пасиба" to "спасибо", "спасиба" to "спасибо", "спосибо" to "спасибо",
        "што" to "что", "щас" to "сейчас", "сичас" to "сейчас", "сейчс" to "сейчас",
        "хорашо" to "хорошо", "харашо" to "хорошо", "пака" to "пока", "кагда" to "когда",
        "патом" to "потом", "патому" to "потому", "севодня" to "сегодня", "завтро" to "завтра",
        "вчира" to "вчера", "клавиотура" to "клавиатура", "тилефон" to "телефон",
        "teh" to "the", "helo" to "hello", "thx" to "thanks", "pls" to "please",
        "becouse" to "because", "frend" to "friend", "recieve" to "receive"
    )

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        loadPrefs()
        initSpellChecker()
        refreshThemeBackground()
        if (screenMode == "keyboard") {
            renderKeys()
            requestSpellCheck()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { spellSession?.close() } catch (_: Exception) {}
        try { toneGen?.release() } catch (_: Exception) {}
    }

    private fun initSpellChecker() {
        try {
            spellSession?.close()
            val tsm = getSystemService(Context.TEXT_SERVICES_MANAGER_SERVICE) as? TextServicesManager
            val loc = if (isRussian) Locale("ru", "RU") else Locale.US
            spellSession = tsm?.newSpellCheckerSession(null, loc, this, false)
                ?: tsm?.newSpellCheckerSession(null, null, this, true)
        } catch (_: Exception) {
            spellSession = null
        }
    }

    override fun onGetSuggestions(results: Array<out SuggestionsInfo>?) {
        val info = results?.firstOrNull() ?: return
        val attr = info.suggestionsAttributes
        val looksTypo = (attr and SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO) != 0
        val inDict = (attr and SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY) != 0
        val list = mutableListOf<String>()
        for (i in 0 until minOf(info.suggestionsCount, 3)) {
            val s = info.getSuggestionAt(i)
            if (!s.isNullOrBlank()) list.add(s)
        }
        handler.post {
            lastWordLooksTypo = looksTypo && !inDict
            lastSpellSuggestions = list
            renderSuggestionChips(list)
        }
    }

    override fun onGetSentenceSuggestions(results: Array<out SentenceSuggestionsInfo>?) {
        val ssi = results?.firstOrNull() ?: return
        if (ssi.suggestionsCount <= 0) return
        val info = ssi.getSuggestionsInfoAt(0) ?: return
        onGetSuggestions(arrayOf(info))
    }

    private fun requestSpellCheck() {
        val word = getCurrentWord()
        if (!autoCorrectEnabled || word.length < 2 || isStretchedWord(word)) {
            lastCheckedWord = ""
            lastSpellSuggestions = emptyList()
            lastWordLooksTypo = false
            renderSuggestionChips(emptyList())
            return
        }
        lastCheckedWord = word
        val direct = directTypos[word.lowercase()]
        if (direct != null) {
            lastWordLooksTypo = true
            lastSpellSuggestions = listOf(direct)
            renderSuggestionChips(lastSpellSuggestions)
            return
        }
        try {
            if (spellSession == null) initSpellChecker()
            spellSession?.getSentenceSuggestions(arrayOf(TextInfo(word)), 3)
        } catch (_: Exception) {}
    }

    private fun renderSuggestionChips(list: List<String>) {
        suggestionContainer.removeAllViews()
        for (s in list) {
            suggestionContainer.addView(createVipChip(s, false) { replaceCurrentWord(s) })
        }
    }

    override fun onCreateInputView(): View {
        loadPrefs()
        initSpellChecker()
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

        settingsScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            setPadding(dp(12), dp(12), dp(12), dp(14))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        colorPickerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(14))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        rootFrame = KeyboardRootFrame(this, keyboardContainer, bgPhotoView, effectView).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(bgPhotoView)
            addView(keyboardContainer)
            addView(effectView)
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
        bar.addView(createVipChip("⚙️ VIP", false) { paintMode = false; screenMode = "settings"; updateScreenVisibility() })
        return bar
    }

    private fun isStretchedWord(word: String): Boolean {
        if (word.length < 3) return false
        val lower = word.lowercase()
        if (lower[lower.length - 1] == lower[lower.length - 2]) return true
        var run = 1
        for (i in 1 until lower.length) {
            if (lower[i] == lower[i - 1]) { run++; if (run >= 3) return true } else run = 1
        }
        return false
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
        if (word.isEmpty()) return
        val finalWord = if (word[0].isUpperCase()) replacement.replaceFirstChar { it.uppercase() } else replacement
        ic.deleteSurroundingText(word.length, 0)
        ic.commitText("$finalWord ", 1)
        lastSpellSuggestions = emptyList()
        lastWordLooksTypo = false
        renderSuggestionChips(emptyList())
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
        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(340)) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        list.addView(createVipCard("Темы оформления", listOf(
            "VIP Золото" to "vip_gold", "Рубин" to "ruby", "Сапфир" to "sapphire",
            "Аметист" to "amethyst", "Изумруд" to "emerald", "Киберпанк" to "cyber",
            "Закат" to "sunset", "Карбон" to "carbon", "Арктика" to "arctic",
            "Обсидиан" to "vip_dark", "Своё фото" to "custom"
        ), themeName) {
            if (it == "custom") openGalleryPicker() else { themeName = it; savePref("theme", it); refreshThemeBackground(); renderKeys(); renderSettingsScreen() }
        })

        val photoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(8)) }
        photoRow.addView(createVipActionButton("Загрузить фото из галереи", Color.parseColor("#141418"), getThemeAccent()) { openGalleryPicker() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f) })
        list.addView(photoRow)

        list.addView(createVipCard("Шрифт клавиатуры (RU + EN)", listOf(
            "Обычный" to "default", "Minecraft" to "minecraft", "Serif Жирный" to "serif_bold",
            "Курсив" to "italic", "Моно" to "mono", "Тонкий" to "thin",
            "Сжатый" to "condensed", "Широкий" to "wide", "Наклонный" to "slant", "Неон-тень" to "neon_shadow"
        ), fontStyle) {
            fontStyle = it; savePref("fontStyle", it); renderKeys(); renderSettingsScreen()
        })

        list.addView(createVipCard("Анимация нажатия", listOf(
            "Радужный" to "rainbow", "Неон" to "neon", "Золото" to "gold", "Глитч" to "glitch",
            "Желе" to "jelly", "Переворот" to "flip", "Дрожь" to "shake", "Хлопок" to "pop",
            "Плавный" to "smooth", "Пружина" to "bounce", "Вспышка" to "flash", "Волна" to "pulse", "Выкл" to "none"
        ), pressAnim) {
            pressAnim = it; savePref("pressAnim", it); renderSettingsScreen()
        })

        list.addView(createVipCard("Анимации фона", listOf("Снег" to "snow", "Матрица" to "matrix", "Дождь" to "rain", "Сакура" to "sakura", "Аврора" to "aurora", "Кибер" to "cyber", "Звёзды" to "stars", "Искры" to "fire", "Выкл" to "none"), bgEffect) {
            bgEffect = it; savePref("bgEffect", it); effectView.setEffect(it); renderSettingsScreen()
        })

        list.addView(createVipCard("Автоисправление (Все слова)", listOf("Включено" to "on", "Выключено" to "off"), if (autoCorrectEnabled) "on" else "off") {
            autoCorrectEnabled = (it == "on"); savePref("autoCorrect", it); renderSettingsScreen()
        })

        list.addView(createVipCard("Вибрация", listOf("Выкл" to "off", "Слабая" to "light", "Средняя" to "medium", "Сильная" to "strong"), vibroMode) {
            vibroMode = it; savePref("vibroMode", it); triggerFeedback(settingsScreen); renderSettingsScreen()
        })

        list.addView(createVipCard("Звук", listOf("Выкл" to "off", "Стандарт" to "standard", "Клик" to "click", "Мягкий" to "soft"), soundMode) {
            soundMode = it; savePref("soundMode", it); triggerFeedback(settingsScreen); renderSettingsScreen()
        })

        val colorRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, dp(6)) }
        colorRow.addView(createVipActionButton("Красить кнопки", Color.parseColor("#141418"), getThemeAccent()) { screenMode = "color"; updateScreenVisibility() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1.4f).apply { setMargins(0, 0, dp(4), 0) } })
        colorRow.addView(createVipActionButton("Сбросить цвета", Color.parseColor("#111115"), Color.parseColor("#3F3F46")) { clearAllKeyColors(); renderKeys() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(4), 0, 0, 0) } })
        list.addView(colorRow)

        scroll.addView(list)
        settingsScreen.addView(scroll)
        settingsScreen.addView(createVipActionButton("Готово", getThemeAccent(), Color.WHITE) { screenMode = "keyboard"; updateScreenVisibility() }.apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply { setMargins(0, dp(10), 0, 0) } })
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
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#121218"), Color.parseColor("#0A0A0E"))).apply { cornerRadius = dp(16).toFloat(); setStroke(dp(1), Color.parseColor("#2A2A34")) }
            setPadding(dp(10), dp(8), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(8)) }
        }
        card.addView(TextView(this).apply { text = title; setTextColor(Color.parseColor("#E4E4E7")); typeface = Typeface.DEFAULT_BOLD; setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(2), 0, 0, dp(6)) })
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
                cornerRadius = dp(11).toFloat()
                if (active) { setColor(accent); setStroke(dp(1), Color.WHITE) } else { setColor(Color.parseColor("#1A1A22")); setStroke(dp(1), Color.parseColor("#32323E")) }
            }
            setPadding(dp(12), dp(7), dp(12), dp(7))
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

        var spaceDownX = 0f; var spaceSwiped = false
        btn.setOnTouchListener { v, event ->
            if (keyId == " " && !paintMode) {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        spaceDownX = event.x; spaceSwiped = false
                        val cur = getKeyColor(keyId) ?: defTop
                        playPressEffect(v, bg, cur, if (getKeyColor(keyId) != null) blendColors(cur, Color.BLACK, 0.25f) else defBot, defStroke)
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!spaceSwiped && abs(event.x - spaceDownX) > dp(38)) {
                            spaceSwiped = true; triggerFeedback(v); isSymbols = false; isRussian = !isRussian
                            initSpellChecker(); renderKeys()
                        }
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_UP -> { if (!spaceSwiped) { triggerFeedback(v); handleKey(" ") }; return@setOnTouchListener true }
                    else -> return@setOnTouchListener true
                }
            }

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    triggerFeedback(v)
                    if (paintMode) {
                        saveKeyColor(keyId, selectedPaintColor)
                        val dark = blendColors(selectedPaintColor, Color.BLACK, 0.25f)
                        bg.colors = intArrayOf(selectedPaintColor, dark)
                        playPressEffect(v, bg, selectedPaintColor, dark, defStroke)
                        return@setOnTouchListener true
                    }
                    val curTop = getKeyColor(keyId) ?: defTop
                    val curBot = if (getKeyColor(keyId) != null) blendColors(curTop, Color.BLACK, 0.25f) else defBot
                    playPressEffect(v, bg, curTop, curBot, defStroke)
                    if (keyId == "⌫") {
                        isDeleting = true; deleteStartTime = System.currentTimeMillis()
                        deleteSelectionOrChar(); requestSpellCheck()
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

    private fun playPressEffect(v: View, bg: GradientDrawable, baseTop: Int, baseBot: Int, baseStroke: Int) {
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
                val hi = blendColors(baseTop, Color.WHITE, if (pressAnim == "flash") 0.65f else 0.32f)
                ValueAnimator.ofArgb(hi, baseTop).apply {
                    duration = if (pressAnim == "flash") 280L else 220L
                    addUpdateListener { bg.colors = intArrayOf(it.animatedValue as Int, baseBot) }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot) }
                    })
                }.start()
            }
        }

        v.animate().cancel()
        v.rotation = 0f; v.rotationY = 0f; v.translationX = 0f
        when (pressAnim) {
            "smooth", "rainbow", "neon", "gold" -> { v.scaleX = 0.84f; v.scaleY = 0.84f; v.animate().scaleX(1f).scaleY(1f).setDuration(200L).setInterpolator(DecelerateInterpolator()).start() }
            "bounce" -> { v.scaleX = 0.74f; v.scaleY = 0.74f; v.animate().scaleX(1f).scaleY(1f).setDuration(280L).setInterpolator(OvershootInterpolator(3f)).start() }
            "pulse" -> { v.scaleX = 1.24f; v.scaleY = 1.24f; v.animate().scaleX(1f).scaleY(1f).setDuration(220L).setInterpolator(DecelerateInterpolator()).start() }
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
        btn.paintFlags = btn.paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
        when (fontStyle) {
            "minecraft" -> { btn.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); btn.setShadowLayer(0.5f, 5f, 5f, Color.BLACK); btn.letterSpacing = 0.08f }
            "serif_bold" -> btn.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            "italic" -> btn.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            "mono" -> btn.typeface = Typeface.MONOSPACE
            "thin" -> btn.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            "condensed" -> btn.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            "wide" -> { btn.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); btn.letterSpacing = 0.16f }
            "slant" -> { btn.typeface = Typeface.DEFAULT_BOLD; btn.paint.textSkewX = -0.30f }
            "neon_shadow" -> { btn.typeface = Typeface.DEFAULT_BOLD; btn.setShadowLayer(12f, 0f, 0f, getThemeAccent()) }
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
            "🌐" -> { isSymbols = false; isRussian = !isRussian; initSpellChecker(); handler.postDelayed({ renderKeys() }, 90L) }
            " " -> {
                if (autoCorrectEnabled) {
                    val word = getCurrentWord()
                    if (word.length >= 2 && !isStretchedWord(word)) {
                        val direct = directTypos[word.lowercase()]
                        if (direct != null) { replaceCurrentWord(direct); return }
                        if (word == lastCheckedWord && lastWordLooksTypo && lastSpellSuggestions.isNotEmpty()) {
                            replaceCurrentWord(lastSpellSuggestions[0]); return
                        }
                    }
                }
                ic.commitText(" ", 1); requestSpellCheck()
            }
            "↵" -> { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)); requestSpellCheck() }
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
                requestSpellCheck()
            }
        }
    }

    private fun loadPrefs() {
        val p = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
        pressAnim = p.getString("pressAnim", "rainbow") ?: "rainbow"
        bgEffect = p.getString("bgEffect", "none") ?: "none"
        fontStyle = p.getString("fontStyle", "default") ?: "default"
        vibroMode = p.getString("vibroMode", "medium") ?: "medium"
        soundMode = p.getString("soundMode", "standard") ?: "standard"
        themeName = p.getString("theme", "vip_gold") ?: "vip_gold"
        autoCorrectEnabled = (p.getString("autoCorrect", "on") ?: "on") == "on"
    }

    private fun savePref(key: String, value: String) = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE).edit().putString(key, value).apply()
    private fun dp(value: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
