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
    private val handler = Handler(Looper.getMainLooper())
    private var deleteStartTime = 0L
    private var isDeleting = false

    private val deleteRunnable = object : Runnable {
        override fun run() {
            if (!isDeleting) return
            deleteSelectionOrChar()
            triggerFeedback(null)
            updateSuggestions()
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
        "хорашо" to "хорошо", "харашо" to "хорошо", "хорошр" to "хорошо",
        "пака" to "пока", "кагда" to "когда", "патом" to "потом", "патому" to "потому",
        "севодня" to "сегодня", "завтро" to "завтра", "вчира" to "вчера",
        "клавиотура" to "клавиатура", "клавиаутра" to "клавиатура", "алавиатуры" to "клавиатуры",
        "тилефон" to "телефон", "анимацыи" to "анимации", "анимпции" to "анимации",
        "щрифты" to "шрифты", "шрмфты" to "шрифты", "кнорки" to "кнопки", "кнопи" to "кнопки",
        "примпрно" to "примерно", "почемы" to "почему", "правельно" to "правильно",
        "правиьнее" to "правильнее", "качественее" to "качественнее", "миллиаржер" to "миллиардер",
        "teh" to "the", "helo" to "hello", "thx" to "thanks", "pls" to "please",
        "becouse" to "because", "frend" to "friend", "recieve" to "receive", "wrold" to "world",
        "keybord" to "keyboard", "setings" to "settings", "colro" to "color"
    )

    private val ruDict = listOf(
        "привет", "пока", "спасибо", "пожалуйста", "хорошо", "нормально", "отлично", "супер",
        "сегодня", "завтра", "вчера", "сейчас", "потом", "когда", "почему", "зачем", "потому",
        "который", "человек", "время", "деньги", "работа", "школа", "телефон", "компьютер",
        "клавиатура", "клавиатуры", "настройки", "анимация", "анимации", "красиво", "сделать",
        "сделай", "добавить", "добавь", "нужно", "можно", "просто", "очень", "только", "всегда",
        "никогда", "может", "будет", "знаю", "думаю", "хочу", "надо", "давай", "помоги",
        "смотреть", "писать", "играть", "цвет", "кнопка", "кнопки", "экран", "язык", "звук",
        "шрифт", "шрифты", "тема", "темы", "фото", "картинка", "быстро", "быстрее", "удалить",
        "удаление", "текст", "слово", "слова", "правильно", "примерно", "больше", "меньше",
        "шире", "выше", "ниже", "вибрация", "эффект", "эффекты", "радужный", "пробел", "автоисправление"
    )

    private val enDict = listOf(
        "hello", "world", "thanks", "please", "sorry", "good", "great", "awesome", "perfect",
        "today", "tomorrow", "yesterday", "always", "never", "maybe", "because", "before", "after",
        "friend", "school", "phone", "keyboard", "settings", "theme", "color", "font", "fonts",
        "style", "animation", "rainbow", "music", "video", "game", "code", "night", "money",
        "luxury", "custom", "delete", "space", "language", "change", "faster", "wider", "better"
    )

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        loadPrefs()
        refreshThemeBackground()
        if (screenMode == "keyboard") {
            renderKeys()
            updateSuggestions()
        }
    }

    override fun onCreateInputView(): View {
        loadPrefs()
        try { toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 75) } catch (_: Exception) {}

        bgPhotoView = BackgroundImageView(this)
        keyboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1), dp(4), dp(1), dp(10))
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
                else -> intArrayOf(Color.parseColor("#111115"), Color.parseColor("#07070A"))
            }
            keyboardContainer.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, bgColors)
        }
    }

    private fun getThemeAccent(): Int = when (themeName) {
        "vip_gold" -> Color.parseColor("#E5C158")
        "cyber" -> Color.parseColor("#F472B6")
        "emerald" -> Color.parseColor("#10B981")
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
        if (screenMode == "keyboard") {
            refreshThemeBackground()
            updatePaintBar()
        }
        rootFrame.requestLayout()
    }

    private fun createTopBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(6))
        }
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        suggestionContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scroll.addView(suggestionContainer)
        bar.addView(scroll)
        bar.addView(createVipChip("⚙️ VIP", false) {
            paintMode = false
            screenMode = "settings"
            updateScreenVisibility()
        })
        return bar
    }

    private fun updateSuggestions() {
        suggestionContainer.removeAllViews()
        if (!autoCorrectEnabled) return
        val word = getCurrentWord()
        if (word.length < 2 || isStretchedWord(word)) return
        for (s in findSuggestions(word)) {
            suggestionContainer.addView(createVipChip(s, false) { replaceCurrentWord(s) })
        }
    }

    private fun isStretchedWord(word: String): Boolean {
        if (word.length < 3) return false
        val lower = word.lowercase()
        if (lower[lower.length - 1] == lower[lower.length - 2]) return true
        var run = 1
        for (i in 1 until lower.length) {
            if (lower[i] == lower[i - 1]) {
                run++
                if (run >= 3) return true
            } else run = 1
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
        updateSuggestions()
    }

    private fun findBestAutoCorrect(word: String): String? {
        if (word.length < 3 || isStretchedWord(word)) return null
        val lower = word.lowercase()
        directTypos[lower]?.let { return it }
        val dict = if (isRussian) ruDict else enDict
        if (dict.contains(lower)) return null

        var best: String? = null
        var bestDist = 3
        for (candidate in dict) {
            if (abs(candidate.length - lower.length) > 1) continue
            val d = levenshtein(lower, candidate)
            if (d in 1 until bestDist) {
                bestDist = d
                best = candidate
            }
        }
        val maxAllowed = if (lower.length >= 6) 2 else 1
        return if (bestDist <= maxAllowed) best else null
    }

    private fun findSuggestions(word: String): List<String> {
        val lower = word.lowercase()
        val result = mutableListOf<String>()
        directTypos[lower]?.let { result.add(it) }
        val dict = if (isRussian) ruDict else enDict
        for (w in dict) {
            if (w.startsWith(lower) && w != lower && !result.contains(w)) {
                result.add(w)
                if (result.size >= 3) return result
            }
        }
        findBestAutoCorrect(lower)?.let { if (!result.contains(it)) result.add(0, it) }
        return result.take(3)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dpArr = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dpArr[0]
            dpArr[0] = i
            for (j in 1..b.length) {
                val temp = dpArr[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dpArr[j] = minOf(dpArr[j] + 1, dpArr[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dpArr[b.length]
    }

    private fun deleteSelectionOrChar() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) ic.commitText("", 1) else ic.deleteSurroundingText(1, 0)
    }

    private fun transformTextByFont(raw: String): String {
        if (fontStyle == "default" || fontStyle == "minecraft") return raw
        val sb = StringBuilder()
        for (ch in raw) sb.append(mapCharToFont(ch, fontStyle))
        return sb.toString()
    }

    private fun mapCharToFont(ch: Char, style: String): String = when (style) {
        "fraktur" -> when (ch) {
            in 'A'..'Z' -> when (ch) {
                'C' -> "ℭ"; 'H' -> "ℌ"; 'I' -> "ℑ"; 'R' -> "ℜ"; 'Z' -> "ℨ"
                else -> String(Character.toChars(0x1D504 + (ch - 'A')))
            }
            in 'a'..'z' -> String(Character.toChars(0x1D51E + (ch - 'a')))
            else -> ch.toString()
        }
        "script" -> when (ch) {
            in 'A'..'Z' -> String(Character.toChars(0x1D4D0 + (ch - 'A')))
            in 'a'..'z' -> String(Character.toChars(0x1D4EA + (ch - 'a')))
            else -> ch.toString()
        }
        "mono" -> when (ch) {
            in 'A'..'Z' -> String(Character.toChars(0x1D670 + (ch - 'A')))
            in 'a'..'z' -> String(Character.toChars(0x1D68A + (ch - 'a')))
            in '0'..'9' -> String(Character.toChars(0x1D7F6 + (ch - '0')))
            else -> ch.toString()
        }
        "double" -> when (ch) {
            in 'A'..'Z' -> when (ch) {
                'C' -> "ℂ"; 'H' -> "ℍ"; 'N' -> "ℕ"; 'P' -> "ℙ"; 'Q' -> "ℚ"; 'R' -> "ℝ"; 'Z' -> "ℤ"
                else -> String(Character.toChars(0x1D538 + (ch - 'A')))
            }
            in 'a'..'z' -> String(Character.toChars(0x1D552 + (ch - 'a')))
            in '0'..'9' -> String(Character.toChars(0x1D7D8 + (ch - '0')))
            else -> ch.toString()
        }
        "bold_serif" -> when (ch) {
            in 'A'..'Z' -> String(Character.toChars(0x1D400 + (ch - 'A')))
            in 'a'..'z' -> String(Character.toChars(0x1D41A + (ch - 'a')))
            in '0'..'9' -> String(Character.toChars(0x1D7CE + (ch - '0')))
            else -> ch.toString()
        }
        "bubble" -> when (ch) {
            in 'A'..'Z' -> (0x24B6 + (ch - 'A')).toChar().toString()
            in 'a'..'z' -> (0x24D0 + (ch - 'a')).toChar().toString()
            '0' -> "⓪"
            in '1'..'9' -> (0x2460 + (ch - '1')).toChar().toString()
            else -> ch.toString()
        }
        "wide" -> if (ch in '!'..'~') (0xFF01 + (ch - '!')).toChar().toString() else ch.toString()
        else -> ch.toString()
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
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { setMargins(dp(4), 0, dp(8), 0) }
        }
        val changeBtn = createVipActionButton("Цвет", Color.parseColor("#27272A"), Color.parseColor("#52525B")) {
            screenMode = "color"; updateScreenVisibility()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(3), 0, dp(3), 0) } }
        val doneBtn = createVipActionButton("Готово", Color.parseColor("#16A34A"), Color.parseColor("#4ADE80")) {
            paintMode = false; updatePaintBar()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1.5f).apply { setMargins(dp(3), 0, dp(3), 0) } }
        paintBottomBar.addView(preview); paintBottomBar.addView(changeBtn); paintBottomBar.addView(doneBtn)
    }

    private fun renderSettingsScreen() {
        settingsScreen.removeAllViews()
        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(340)) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        list.addView(createVipCard("Темы оформления", listOf("VIP Золото" to "vip_gold", "Обсидиан" to "vip_dark", "Киберпанк" to "cyber", "Изумруд" to "emerald", "Своё фото" to "custom"), themeName) {
            if (it == "custom") openGalleryPicker() else { themeName = it; savePref("theme", it); refreshThemeBackground(); renderKeys(); renderSettingsScreen() }
        })

        val photoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(8)) }
        photoRow.addView(createVipActionButton("Загрузить фото из галереи", Color.parseColor("#141418"), getThemeAccent()) { openGalleryPicker() }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f) })
        list.addView(photoRow)

        list.addView(createVipCard("Шрифт (Unicode + Стиль)", listOf("Обычный" to "default", "𝔊𝔬𝔱𝔥𝔦𝔠" to "fraktur", "𝓢𝓬𝓻𝓲𝓹𝓽" to "script", "𝙼𝚘𝚗𝚘" to "mono", "𝔻𝕠𝕦𝕓𝕝𝕖" to "double", "𝐁𝐨𝐥𝐝" to "bold_serif", "Ⓑⓤⓑⓑⓛⓔ" to "bubble", "Ｗｉｄｅ" to "wide", "Minecraft" to "minecraft"), fontStyle) {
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

        list.addView(createVipCard("Автоисправление", listOf("Включено" to "on", "Выключено" to "off"), if (autoCorrectEnabled) "on" else "off") {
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
        val wheel = ColorWheelView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(250))
            setInitialColor(selectedPaintColor)
        }
        val slider = BrightnessSliderView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)).apply { setMargins(dp(16), dp(4), dp(16), dp(12)) }
        }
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
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#121218"), Color.parseColor("#0A0A0E"))).apply {
                cornerRadius = dp(16).toFloat(); setStroke(dp(1), Color.parseColor("#2A2A34"))
            }
            setPadding(dp(10), dp(8), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(8)) }
        }
        card.addView(TextView(this).apply {
            text = title; setTextColor(Color.parseColor("#E4E4E7")); typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); setPadding(dp(2), 0, 0, dp(6))
        })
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
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)).apply { setMargins(0, dp(2), 0, dp(3)) }
            }
            for (n in numRow) {
                val btn = createKeyButton(n, transformTextByFont(n), 1f, false, true)
                activeButtons.add(n to btn); numLayout.addView(btn)
            }
            keysContainer.addView(numLayout)
        }

        val rows = when { isSymbols -> symRows; isRussian -> ruRows; else -> enRows }
        for (row in rows) {
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)).apply { setMargins(0, dp(2), 0, dp(2)) }
            }
            for (key in row) {
                val display = when {
                    key == "⇧" -> if (isCapsLocked) "⇪" else if (isCaps) "⬆" else "⇧"
                    key.length == 1 && !isSymbols -> transformTextByFont(if (isCaps) key.uppercase() else key)
                    else -> key
                }
                val isSpec = key == "⇧" || key == "⌫"
                val btn = createKeyButton(key, display, if (isSpec) 1.25f else 1f, isSpec, false)
                activeButtons.add(key to btn); rowLayout.addView(btn)
            }
            keysContainer.addView(rowLayout)
        }

        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(60)).apply { setMargins(0, dp(3), 0, dp(2)) }
        }
        val bItems = listOf(
            Triple("123", if (isSymbols) "АБВ" else "123", 1.25f to true),
            Triple("🌐", "🌐", 1.0f to true),
            Triple(",", ",", 0.9f to false),
            Triple(" ", if (isRussian) "Русский ⇄" else "English ⇄", 3.7f to false),
            Triple(".", ".", 0.9f to false),
            Triple("↵", "↵", 1.45f to true)
        )
        for ((id, lbl, wf) in bItems) {
            val btn = createKeyButton(id, lbl, wf.first, wf.second, false)
            activeButtons.add(id to btn); bottomRow.addView(btn)
        }
        keysContainer.addView(bottomRow)
    }

    private fun updateLabelsOnly() {
        for ((keyId, btn) in activeButtons) {
            if (keyId == "⇧") {
                btn.text = if (isCapsLocked) "⇪" else if (isCaps) "⬆" else "⇧"
            } else if (!isSymbols && keyId.length == 1 && keyId[0].isLetter()) {
                btn.text = transformTextByFont(if (isCaps) keyId.uppercase() else keyId)
            }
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
            else -> Triple(Color.parseColor(if (isSpecial) "#34343F" else "#25252E"), Color.parseColor(if (isSpecial) "#212129" else "#16161C"), Color.parseColor("#40404D"))
        }
    }

    private fun createKeyButton(keyId: String, label: String, weight: Float, isSpecial: Boolean, isNumberRow: Boolean): Button {
        val (defTop, defBot, defStroke) = getDefaultKeyColors(isSpecial)
        val saved = getKeyColor(keyId)
        val topColor = saved ?: defTop
        val botColor = if (saved != null) blendColors(saved, Color.BLACK, 0.25f) else defBot

        val bg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(topColor, botColor)).apply {
            cornerRadius = dp(10).toFloat(); setStroke(dp(1), defStroke)
        }

        val btn = Button(this).apply {
            text = label; isAllCaps = false; stateListAnimator = null; isHapticFeedbackEnabled = true
            setTextColor(if (keyId == " ") Color.parseColor("#A1A1AA") else Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, when { keyId == " " -> 14f; isNumberRow -> 17f; fontStyle == "minecraft" -> 18f; else -> 21f })
            gravity = Gravity.CENTER; background = bg; setPadding(0, 0, 0, 0)
            applyVisualFont(this)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, weight).apply { setMargins(dp(1), 0, dp(1), 0) }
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
                            spaceSwiped = true; triggerFeedback(v); isSymbols = false; isRussian = !isRussian; renderKeys()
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
                        deleteSelectionOrChar(); updateSuggestions()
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
                duration = 380L
                addUpdateListener { a ->
                    val r = Color.HSVToColor(floatArrayOf(a.animatedValue as Float, 0.85f, 1f))
                    bg.colors = intArrayOf(r, blendColors(r, Color.BLACK, 0.2f)); bg.setStroke(dp(2), Color.WHITE)
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(dp(1), baseStroke) }
                })
            }.start()
            "neon", "gold" -> {
                val c0 = if (pressAnim == "gold") Color.parseColor("#FACC15") else getThemeAccent()
                ValueAnimator.ofArgb(c0, baseTop).apply {
                    duration = 280L
                    addUpdateListener { a -> val c = a.animatedValue as Int; bg.colors = intArrayOf(c, blendColors(c, Color.BLACK, 0.25f)); bg.setStroke(dp(2), c0) }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(dp(1), baseStroke) }
                    })
                }.start()
            }
            "glitch" -> {
                bg.colors = intArrayOf(Color.CYAN, Color.MAGENTA); bg.setStroke(dp(2), Color.WHITE)
                handler.postDelayed({ bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(dp(1), baseStroke) }, 110L)
            }
            else -> {
                val hi = blendColors(baseTop, Color.WHITE, if (pressAnim == "flash") 0.55f else 0.25f)
                ValueAnimator.ofArgb(hi, baseTop).apply {
                    duration = if (pressAnim == "flash") 260L else 200L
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
            "smooth", "rainbow", "neon", "gold" -> { v.scaleX = 0.88f; v.scaleY = 0.88f; v.animate().scaleX(1f).scaleY(1f).setDuration(180L).setInterpolator(DecelerateInterpolator()).start() }
            "bounce" -> { v.scaleX = 0.80f; v.scaleY = 0.80f; v.animate().scaleX(1f).scaleY(1f).setDuration(260L).setInterpolator(OvershootInterpolator(2.5f)).start() }
            "pulse" -> { v.scaleX = 1.16f; v.scaleY = 1.16f; v.animate().scaleX(1f).scaleY(1f).setDuration(200L).setInterpolator(DecelerateInterpolator()).start() }
            "jelly" -> { v.scaleX = 1.22f; v.scaleY = 0.78f; v.animate().scaleX(1f).scaleY(1f).setDuration(280L).setInterpolator(OvershootInterpolator(3f)).start() }
            "flip" -> { v.rotationY = -55f; v.animate().rotationY(0f).setDuration(240L).setInterpolator(DecelerateInterpolator()).start() }
            "shake", "glitch" -> { v.translationX = dp(4).toFloat(); v.animate().translationX(0f).setDuration(150L).setInterpolator(OvershootInterpolator(5f)).start() }
            "pop" -> { v.scaleX = 1.28f; v.scaleY = 1.28f; v.alpha = 0.6f; v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200L).setInterpolator(DecelerateInterpolator()).start() }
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
                        val attrs = VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_TOUCH).build()
                        vib.vibrate(VibrationEffect.createOneShot(ms, amp), attrs)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        @Suppress("DEPRECATION")
                        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()
                        @Suppress("DEPRECATION")
                        vib.vibrate(VibrationEffect.createOneShot(ms, amp), attrs)
                    } else {
                        @Suppress("DEPRECATION")
                        vib.vibrate(ms)
                    }
                    vibrated = true
                }
            } catch (_: Exception) {}
            if (!vibrated) {
                v?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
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
            } catch (_: Exception) {}
        }
    }

    private fun applyVisualFont(btn: Button) {
        btn.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT); btn.letterSpacing = 0f
        when (fontStyle) {
            "minecraft" -> { btn.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); btn.setShadowLayer(0.5f, 4f, 4f, Color.BLACK); btn.letterSpacing = 0.08f }
            "script" -> btn.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            "fraktur", "bold_serif" -> btn.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            "mono" -> btn.typeface = Typeface.MONOSPACE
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
                    val fixed = findBestAutoCorrect(getCurrentWord())
                    if (fixed != null) { replaceCurrentWord(fixed); return }
                }
                ic.commitText(" ", 1); updateSuggestions()
            }
            "↵" -> { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)); updateSuggestions() }
            "⇧" -> {
                val now = System.currentTimeMillis()
                if (isCapsLocked) {
                    isCapsLocked = false
                    isCaps = false
                } else if (isCaps && (now - lastShiftTapTime) < 400L) {
                    isCapsLocked = true
                    isCaps = true
                } else {
                    isCaps = !isCaps
                }
                lastShiftTapTime = now
                updateLabelsOnly()
            }
            else -> {
                val raw = if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key
                ic.commitText(if (!isSymbols && key.length == 1) transformTextByFont(raw) else raw, 1)
                if (isCaps && !isCapsLocked) { isCaps = false; updateLabelsOnly() }
                updateSuggestions()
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
