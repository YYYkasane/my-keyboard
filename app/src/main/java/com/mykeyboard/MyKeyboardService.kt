package com.mykeyboard

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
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
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import kotlin.math.abs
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
        try {
            toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 75)
        } catch (_: Exception) {
        }

        bgPhotoView = BackgroundImageView(this)

        keyboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1), dp(4), dp(1), dp(10))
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
            setPadding(dp(4), dp(8), dp(4), dp(2))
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

        rootFrame = KeyboardRootFrame(this, keyboardContainer, bgPhotoView, effectView).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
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
            val bmp = BitmapFactory.decodeFile(customFile.absolutePath)
            bgPhotoView.setImage(bmp)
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

        val settingsBtn = createVipChip("⚙️ VIP", false) {
            paintMode = false
            screenMode = "settings"
            updateScreenVisibility()
        }

        bar.addView(scroll)
        bar.addView(settingsBtn)
        return bar
    }

    private fun updateSuggestions() {
        suggestionContainer.removeAllViews()
        if (!autoCorrectEnabled) return

        val word = getCurrentWord()
        if (word.length < 2 || isStretchedWord(word)) return

        val matches = findSuggestions(word)
        for (s in matches) {
            val chip = createVipChip(s, false) {
                replaceCurrentWord(s)
            }
            suggestionContainer.addView(chip)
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
            } else {
                run = 1
            }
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
        val finalWord = if (word[0].isUpperCase()) {
            replacement.replaceFirstChar { it.uppercase() }
        } else replacement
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
        findBestAutoCorrect(lower)?.let {
            if (!result.contains(it)) result.add(0, it)
        }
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
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
    }

    private fun transformTextByFont(raw: String): String {
        if (fontStyle == "default" || fontStyle == "minecraft") return raw
        val sb = StringBuilder()
        for (ch in raw) {
            sb.append(mapCharToFont(ch, fontStyle))
        }
        return sb.toString()
    }

    private fun mapCharToFont(ch: Char, style: String): String {
        return when (style) {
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
            "wide" -> when (ch) {
                in '!'..'~' -> (0xFF01 + (ch - '!')).toChar().toString()
                else -> ch.toString()
            }
            else -> ch.toString()
        }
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
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply {
                setMargins(dp(4), 0, dp(8), 0)
            }
        }

        val changeColorBtn = createVipActionButton("Цвет", Color.parseColor("#27272A"), Color.parseColor("#52525B")) {
            screenMode = "color"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
        }

        val doneBtn = createVipActionButton("Готово", Color.parseColor("#16A34A"), Color.parseColor("#4ADE80")) {
            paintMode = false
            updatePaintBar()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1.5f).apply {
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
                dp(340)
            )
        }

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        list.addView(createVipCard("Темы оформления", listOf(
            "VIP Золото" to "vip_gold",
            "Обсидиан" to "vip_dark",
            "Киберпанк" to "cyber",
            "Изумруд" to "emerald",
            "Своё фото" to "custom"
        ), themeName) {
            if (it == "custom") {
                openGalleryPicker()
            } else {
                themeName = it
                savePref("theme", it)
                refreshThemeBackground()
                renderKeys()
                renderSettingsScreen()
            }
        })

        val photoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(8))
        }
        photoRow.addView(createVipActionButton("Загрузить фото из галереи", Color.parseColor("#141418"), getThemeAccent()) {
            openGalleryPicker()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
        })
        list.addView(photoRow)

        list.addView(createVipCard("Шрифт (Unicode + Стиль)", listOf(
            "Обычный" to "default",
            "𝔊𝔬𝔱𝔥𝔦𝔠" to "fraktur",
            "𝓢𝓬𝓻𝓲𝓹𝓽" to "script",
            "𝙼𝚘𝚗𝚘" to "mono",
            "𝔻𝕠𝕦𝕓𝕝𝕖" to "double",
            "𝐁𝐨𝐥𝐝" to "bold_serif",
            "Ⓑⓤⓑⓑⓛⓔ" to "bubble",
            "Ｗｉｄｅ" to "wide",
            "Minecraft" to "minecraft"
        ), fontStyle) {
            fontStyle = it
            savePref("fontStyle", it)
            renderKeys()
            renderSettingsScreen()
        })

        list.addView(createVipCard("Анимация нажатия", listOf(
            "Радужный" to "rainbow",
            "Неон" to "neon",
            "Плавный" to "smooth",
            "Пружина" to "bounce",
            "Вспышка" to "flash",
            "Волна" to "pulse",
            "Выкл" to "none"
        ), pressAnim) {
            pressAnim = it
            savePref("pressAnim", it)
            renderSettingsScreen()
        })

        list.addView(createVipCard("Анимации фона", listOf(
            "Снег" to "snow",
            "Матрица" to "matrix",
            "Дождь" to "rain",
            "Сакура" to "sakura",
            "Аврора" to "aurora",
            "Кибер" to "cyber",
            "Звёзды" to "stars",
            "Искры" to "fire",
            "Выкл" to "none"
        ), bgEffect) {
            bgEffect = it
            savePref("bgEffect", it)
            effectView.setEffect(it)
            renderSettingsScreen()
        })

        list.addView(createVipCard("Автоисправление", listOf(
            "Включено" to "on",
            "Выключено" to "off"
        ), if (autoCorrectEnabled) "on" else "off") {
            autoCorrectEnabled = (it == "on")
            savePref("autoCorrect", it)
            renderSettingsScreen()
        })

        list.addView(createVipCard("Вибрация", listOf(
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

        list.addView(createVipCard("Звук", listOf(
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
            setPadding(0, dp(4), 0, dp(6))
        }
        colorRow.addView(createVipActionButton("Красить кнопки", Color.parseColor("#141418"), getThemeAccent()) {
            screenMode = "color"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1.4f).apply {
                setMargins(0, 0, dp(4), 0)
            }
        })
        colorRow.addView(createVipActionButton("Сбросить цвета", Color.parseColor("#111115"), Color.parseColor("#3F3F46")) {
            clearAllKeyColors()
            renderKeys()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
        })
        list.addView(colorRow)

        scroll.addView(list)
        settingsScreen.addView(scroll)

        val closeBtn = createVipActionButton("Готово", getThemeAccent(), Color.WHITE) {
            screenMode = "keyboard"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply { setMargins(0, dp(10), 0, 0) }
        }
        settingsScreen.addView(closeBtn)
    }

    private fun openGalleryPicker() {
        val intent = Intent(this, ThemePickerActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun renderColorPickerScreen() {
        colorPickerScreen.removeAllViews()

        val wheel = ColorWheelView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(250)
            )
            setInitialColor(selectedPaintColor)
        }

        val slider = BrightnessSliderView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(38)
            ).apply { setMargins(dp(16), dp(4), dp(16), dp(12)) }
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

        val backBtn = createVipActionButton("Назад", Color.parseColor("#18181B"), Color.parseColor("#3F3F46")) {
            screenMode = "settings"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                setMargins(0, 0, dp(4), 0)
            }
        }

        val startPaintBtn = createVipActionButton("Красить клавиши", Color.parseColor("#16A34A"), Color.parseColor("#4ADE80")) {
            paintMode = true
            screenMode = "keyboard"
            updateScreenVisibility()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(46), 1.6f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
        }

        btnRow.addView(backBtn)
        btnRow.addView(startPaintBtn)

        colorPickerScreen.addView(wheel)
        colorPickerScreen.addView(slider)
        colorPickerScreen.addView(btnRow)
    }

    private fun createVipCard(
        title: String,
        options: List<Pair<String, String>>,
        current: String,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val cardBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#121218"), Color.parseColor("#0A0A0E"))
        ).apply {
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), Color.parseColor("#2A2A34"))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(10), dp(8), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(8)) }
        }

        val label = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#E4E4E7"))
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(2), 0, 0, dp(6))
        }
        card.addView(label)

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val items = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        for ((name, value) in options) {
            items.addView(createVipChip(name, current == value) { onSelect(value) })
        }
        scroll.addView(items)
        card.addView(scroll)
        return card
    }

    private fun createVipChip(
        text: String,
        active: Boolean,
        onClick: () -> Unit
    ): TextView {
        val accent = getThemeAccent()
        val bg = GradientDrawable().apply {
            cornerRadius = dp(11).toFloat()
            if (active) {
                setColor(accent)
                setStroke(dp(1), Color.WHITE)
            } else {
                setColor(Color.parseColor("#1A1A22"))
                setStroke(dp(1), Color.parseColor("#32323E"))
            }
        }
        return TextView(this).apply {
            this.text = text
            setTextColor(if (active && themeName == "vip_gold") Color.BLACK else Color.WHITE)
            typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = bg
            setPadding(dp(12), dp(7), dp(12), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, dp(6), 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun createVipActionButton(
        text: String,
        bgColor: Int,
        strokeColor: Int,
        onClick: () -> Unit
    ): Button {
        val bg = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(bgColor)
            setStroke(dp(1), strokeColor)
        }
        return Button(this).apply {
            this.text = text
            isAllCaps = false
            stateListAnimator = null
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (bgColor == Color.parseColor("#E5C158")) Color.BLACK else Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = bg
            setOnClickListener { onClick() }
        }
    }

    private fun renderKeys() {
        keysContainer.removeAllViews()
        activeButtons.clear()

        if (!isSymbols) {
            val numLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(46)
                ).apply { setMargins(0, dp(2), 0, dp(3)) }
            }
            for (n in numRow) {
                val btn = createKeyButton(n, transformTextByFont(n), 1f, false, true)
                activeButtons.add(n to btn)
                numLayout.addView(btn)
            }
            keysContainer.addView(numLayout)
        }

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
                    dp(64)
                ).apply { setMargins(0, dp(2), 0, dp(2)) }
            }
            for (key in row) {
                val rawLabel = if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key
                val displayLabel = if (key.length == 1 && !isSymbols) transformTextByFont(rawLabel) else rawLabel
                val isSpecial = key == "⇧" || key == "⌫"
                val weight = if (isSpecial) 1.25f else 1f
                val btn = createKeyButton(key, displayLabel, weight, isSpecial, false)
                activeButtons.add(key to btn)
                rowLayout.addView(btn)
            }
            keysContainer.addView(rowLayout)
        }

        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(60)
            ).apply { setMargins(0, dp(3), 0, dp(2)) }
        }

        val symBtn = createKeyButton("123", if (isSymbols) "АБВ" else "123", 1.25f, true, false)
        val langBtn = createKeyButton("🌐", "🌐", 1.0f, true, false)
        val commaBtn = createKeyButton(",", ",", 0.9f, false, false)
        val spaceLabel = if (isRussian) "Русский ⇄" else "English ⇄"
        val spaceBtn = createKeyButton(" ", spaceLabel, 3.7f, false, false)
        val dotBtn = createKeyButton(".", ".", 0.9f, false, false)
        val enterBtn = createKeyButton("↵", "↵", 1.45f, true, false)

        activeButtons.add("123" to symBtn)
        activeButtons.add("🌐" to langBtn)
        activeButtons.add("," to commaBtn)
        activeButtons.add(" " to spaceBtn)
        activeButtons.add("." to dotBtn)
        activeButtons.add("↵" to enterBtn)

        bottomRow.addView(symBtn)
        bottomRow.addView(langBtn)
        bottomRow.addView(commaBtn)
        bottomRow.addView(spaceBtn)
        bottomRow.addView(dotBtn)
        bottomRow.addView(enterBtn)

        keysContainer.addView(bottomRow)
    }

    private fun updateLabelsOnly() {
        for ((keyId, btn) in activeButtons) {
            if (!isSymbols && keyId.length == 1 && keyId[0].isLetter()) {
                val raw = if (isCaps) keyId.uppercase() else keyId
                btn.text = transformTextByFont(raw)
            }
        }
    }

    private fun getDefaultKeyColors(isSpecial: Boolean): Triple<Int, Int, Int> {
        if (themeName == "custom") {
            val top = if (isSpecial) Color.argb(185, 52, 52, 64) else Color.argb(160, 24, 24, 32)
            val bot = if (isSpecial) Color.argb(185, 34, 34, 44) else Color.argb(160, 14, 14, 20)
            val stroke = Color.argb(105, 255, 255, 255)
            return Triple(top, bot, stroke)
        }
        return when (themeName) {
            "vip_gold" -> {
                val top = if (isSpecial) Color.parseColor("#2B2518") else Color.parseColor("#222128")
                val bot = if (isSpecial) Color.parseColor("#18140C") else Color.parseColor("#121216")
                val stroke = if (isSpecial) Color.parseColor("#B8963B") else Color.parseColor("#383326")
                Triple(top, bot, stroke)
            }
            "cyber" -> {
                val top = if (isSpecial) Color.parseColor("#35164D") else Color.parseColor("#231533")
                val bot = if (isSpecial) Color.parseColor("#1E0B2E") else Color.parseColor("#130B1D")
                val stroke = if (isSpecial) Color.parseColor("#F472B6") else Color.parseColor("#472466")
                Triple(top, bot, stroke)
            }
            "emerald" -> {
                val top = if (isSpecial) Color.parseColor("#113D2E") else Color.parseColor("#0F2920")
                val bot = if (isSpecial) Color.parseColor("#082118") else Color.parseColor("#081712")
                val stroke = if (isSpecial) Color.parseColor("#10B981") else Color.parseColor("#1E4D3B")
                Triple(top, bot, stroke)
            }
            else -> {
                val top = if (isSpecial) Color.parseColor("#34343F") else Color.parseColor("#25252E")
                val bot = if (isSpecial) Color.parseColor("#212129") else Color.parseColor("#16161C")
                val stroke = Color.parseColor("#40404D")
                Triple(top, bot, stroke)
            }
        }
    }

    private fun buildKeyDrawable(topColor: Int, botColor: Int, strokeColor: Int): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(topColor, botColor)).apply {
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), strokeColor)
        }
    }

    private fun createKeyButton(
        keyId: String,
        label: String,
        weight: Float,
        isSpecial: Boolean,
        isNumberRow: Boolean
    ): Button {
        val (defTop, defBot, defStroke) = getDefaultKeyColors(isSpecial)
        val saved = getKeyColor(keyId)
        val topColor = saved ?: defTop
        val botColor = if (saved != null) blendColors(saved, Color.BLACK, 0.25f) else defBot

        val bg = buildKeyDrawable(topColor, botColor, defStroke)

        val textSizeSp = when {
            keyId == " " -> 14f
            isNumberRow -> 17f
            fontStyle == "minecraft" -> 18f
            else -> 21f
        }

        val btn = Button(this).apply {
            text = label
            isAllCaps = false
            stateListAnimator = null
            setTextColor(if (keyId == " ") Color.parseColor("#A1A1AA") else Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            gravity = Gravity.CENTER
            background = bg
            setPadding(0, 0, 0, 0)
            applyVisualFont(this)
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                weight
            ).apply { setMargins(dp(1), 0, dp(1), 0) }
        }

        var spaceDownX = 0f
        var spaceSwiped = false

        btn.setOnTouchListener { v, event ->
            if (keyId == " " && !paintMode) {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        spaceDownX = event.x
                        spaceSwiped = false
                        val cur = getKeyColor(keyId) ?: defTop
                        playPressEffect(v, bg, cur, if (getKeyColor(keyId) != null) blendColors(cur, Color.BLACK, 0.25f) else defBot, defStroke)
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - spaceDownX
                        if (!spaceSwiped && abs(dx) > dp(38)) {
                            spaceSwiped = true
                            triggerFeedback(v)
                            isSymbols = false
                            isRussian = !isRussian
                            renderKeys()
                        }
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!spaceSwiped) {
                            triggerFeedback(v)
                            handleKey(" ")
                        }
                        return@setOnTouchListener true
                    }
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
                        isDeleting = true
                        deleteStartTime = System.currentTimeMillis()
                        deleteSelectionOrChar()
                        updateSuggestions()
                        handler.removeCallbacks(deleteRunnable)
                        handler.postDelayed(deleteRunnable, 100L)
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

    private fun playPressEffect(v: View, bg: GradientDrawable, baseTop: Int, baseBot: Int, baseStroke: Int) {
        if (pressAnim == "none") return

        if (pressAnim == "rainbow") {
            val anim = ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 380L
                addUpdateListener { a ->
                    val h = a.animatedValue as Float
                    val rainbow = Color.HSVToColor(floatArrayOf(h, 0.85f, 1f))
                    bg.colors = intArrayOf(rainbow, blendColors(rainbow, Color.BLACK, 0.2f))
                    bg.setStroke(dp(2), Color.WHITE)
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        bg.colors = intArrayOf(baseTop, baseBot)
                        bg.setStroke(dp(1), baseStroke)
                    }
                })
            }
            anim.start()
        } else if (pressAnim == "neon") {
            val neonColor = getThemeAccent()
            val anim = ValueAnimator.ofArgb(neonColor, baseTop).apply {
                duration = 280L
                addUpdateListener { a ->
                    val c = a.animatedValue as Int
                    bg.colors = intArrayOf(c, blendColors(c, Color.BLACK, 0.25f))
                    bg.setStroke(dp(2), neonColor)
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        bg.colors = intArrayOf(baseTop, baseBot)
                        bg.setStroke(dp(1), baseStroke)
                    }
                })
            }
            anim.start()
        } else {
            val highlight = blendColors(baseTop, Color.WHITE, if (pressAnim == "flash") 0.55f else 0.25f)
            val colorAnim = ValueAnimator.ofArgb(highlight, baseTop).apply {
                duration = if (pressAnim == "flash") 260L else 200L
                addUpdateListener { anim ->
                    val c = anim.animatedValue as Int
                    bg.colors = intArrayOf(c, baseBot)
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        bg.colors = intArrayOf(baseTop, baseBot)
                    }
                })
            }
            colorAnim.start()
        }

        v.animate().cancel()
        when (pressAnim) {
            "smooth", "rainbow", "neon" -> {
                v.scaleX = 0.88f
                v.scaleY = 0.88f
                v.animate().scaleX(1f).scaleY(1f).setDuration(180L).setInterpolator(DecelerateInterpolator()).start()
            }
            "bounce" -> {
                v.scaleX = 0.80f
                v.scaleY = 0.80f
                v.animate().scaleX(1f).scaleY(1f).setDuration(260L).setInterpolator(OvershootInterpolator(2.5f)).start()
            }
            "pulse" -> {
                v.scaleX = 1.16f
                v.scaleY = 1.16f
                v.animate().scaleX(1f).scaleY(1f).setDuration(200L).setInterpolator(DecelerateInterpolator()).start()
            }
        }
    }

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(c1) * inv + Color.red(c2) * ratio).toInt()
        val g = (Color.green(c1) * inv + Color.green(c2) * ratio).toInt()
        val b = (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt()
        return Color.argb(Color.alpha(c1), r, g, b)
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

    private fun applyVisualFont(btn: Button) {
        btn.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        btn.letterSpacing = 0f
        when (fontStyle) {
            "minecraft" -> {
                btn.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                btn.setShadowLayer(0.5f, 4f, 4f, Color.BLACK)
                btn.letterSpacing = 0.08f
            }
            "script" -> btn.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            "fraktur", "bold_serif" -> btn.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            "mono" -> btn.typeface = Typeface.MONOSPACE
            else -> btn.typeface = Typeface.DEFAULT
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
            " " -> {
                if (autoCorrectEnabled) {
                    val word = getCurrentWord()
                    val fixed = findBestAutoCorrect(word)
                    if (fixed != null) {
                        replaceCurrentWord(fixed)
                        return
                    }
                }
                ic.commitText(" ", 1)
                updateSuggestions()
            }
            "↵" -> {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                updateSuggestions()
            }
            "⇧" -> {
                isCaps = !isCaps
                updateLabelsOnly()
            }
            else -> {
                val raw = if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key
                val out = if (!isSymbols && key.length == 1) transformTextByFont(raw) else raw
                ic.commitText(out, 1)
                if (isCaps) {
                    isCaps = false
                    updateLabelsOnly()
                }
                updateSuggestions()
            }
        }
    }

    private fun loadPrefs() {
        val prefs = getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
        pressAnim = prefs.getString("pressAnim", "rainbow") ?: "rainbow"
        bgEffect = prefs.getString("bgEffect", "none") ?: "none"
        fontStyle = prefs.getString("fontStyle", "default") ?: "default"
        vibroMode = prefs.getString("vibroMode", "medium") ?: "medium"
        soundMode = prefs.getString("soundMode", "standard") ?: "standard"
        themeName = prefs.getString("theme", "vip_gold") ?: "vip_gold"
        autoCorrectEnabled = (prefs.getString("autoCorrect", "on") ?: "on") == "on"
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

    private class BackgroundImageView(context: Context) : View(context) {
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

    private class KeyboardRootFrame(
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

    private class ColorWheelView(context: Context) : View(context) {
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

    private class BrightnessSliderView(context: Context) : View(context) {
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
                "snow" -> 42
                "matrix" -> 36
                "stars" -> 34
                "rain" -> 105
                "fire" -> 48
                "sakura" -> 28
                "cyber" -> 32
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
                        p.y += p.speedY
                        p.x += p.speedX
                        if (p.y > height) {
                            p.y = -10f
                            p.x = Random.nextFloat() * width
                        }
                    }
                    "sakura" -> {
                        p.y += p.speedY
                        p.x += p.speedX + sin(phase + p.y * 0.02f) * 1.2f
                        if (p.y > height || p.x > width + 20f) {
                            p.y = -15f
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
                    "fire", "cyber" -> {
                        p.y += p.speedY
                        p.x += p.speedX
                        p.alpha -= 2
                        if (p.y < 0f || p.alpha <= 25) {
                            p.y = height + 6f
                            p.x = Random.nextFloat() * width
                            p.alpha = Random.nextInt(150, 235)
                        }
                    }
                    "stars" -> {
                        p.alpha += Random.nextInt(-20, 21)
                        if (p.alpha < 40) p.alpha = 40
                        if (p.alpha > 235) p.alpha = 235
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

        private fun drawSubtleEdgeGlow(canvas: Canvas, glowColor: Int) {
            val w = width.toFloat()
            val h = height.toFloat()
            val edge = 24f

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
            glowPaint.strokeWidth = 1.5f
            glowPaint.color = glowColor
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
                    intArrayOf(
                        Color.argb(26, 16, 185, 129),
                        Color.argb(24, 139, 92, 246),
                        Color.argb(20, 6, 182, 212)
                    ),
                    null,
                    Shader.TileMode.MIRROR
                )
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
                paint.shader = null
                return
            }

            for (p in particles) {
                when (mode) {
                    "snow" -> {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(p.alpha, 255, 255, 255)
                        canvas.drawCircle(p.x, p.y, p.size, paint)
                    }
                    "sakura" -> {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(p.alpha, 249, 168, 212)
                        canvas.drawOval(p.x, p.y, p.x + p.size, p.y + p.size * 0.6f, paint)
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
                    "cyber" -> {
                        paint.style = Paint.Style.FILL
                        paint.color = Color.argb(p.alpha, 34, 211, 238)
                        canvas.drawRect(p.x, p.y, p.x + p.size, p.y + p.size, paint)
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
