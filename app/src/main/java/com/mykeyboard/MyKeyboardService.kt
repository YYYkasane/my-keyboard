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
    private var isCapsLocked = false
    private var lastShiftClickTime = 0L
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
        listOf("@", "#", "$", "%", "&", "-", "+", "(", ")", "/"),
        listOf("*", "\"", "'", ":", ";", "!", "?", "_", ".", "⌫")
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
                "crimson" -> intArrayOf(Color.parseColor("#1A060A"), Color.parseColor("#0B0204"))
                "ocean" -> intArrayOf(Color.parseColor("#051224"), Color.parseColor("#020812"))
                "amethyst" -> intArrayOf(Color.parseColor("#160A24"), Color.parseColor("#0A0412"))
                "sunset" -> intArrayOf(Color.parseColor("#210D08"), Color.parseColor("#12050D"))
                "arctic" -> intArrayOf(Color.parseColor("#0A1A24"), Color.parseColor("#050E14"))
                else -> intArrayOf(Color.parseColor("#111115"), Color.parseColor("#07070A"))
            }
            keyboardContainer.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, bgColors)
        }
    }

    private fun getThemeAccent(): Int = when (themeName) {
        "vip_gold" -> Color.parseColor("#E5C158")
        "cyber" -> Color.parseColor("#F472B6")
        "emerald" -> Color.parseColor("#10B981")
        "crimson" -> Color.parseColor("#EF4444")
        "ocean" -> Color.parseColor("#38BDF8")
        "amethyst" -> Color.parseColor("#C084FC")
        "sunset" -> Color.parseColor("#FB923C")
        "arctic" -> Color.parseColor("#7DD3FC")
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
                dp(345)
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
            "Рубин" to "crimson",
            "Сапфир" to "ocean",
            "Аметист" to "amethyst",
            "Закат" to "sunset",
            "Арктика" to "arctic",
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

        list.addView(createVipCard("Шрифт клавиатуры (RU + EN)", listOf(
            "Обычный" to "default",
            "Gothic" to "gothic",
            "Script" to "script",
            "Mono" to "mono",
            "Wide" to "wide",
            "Compact" to "compact",
            "Bold" to "bold",
            "Italic" to "italic",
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
            "Золото" to "gold",
            "Плавный" to "smooth",
            "Пружина" to "bounce",
            "Вспышка" to "flash",
            "Волна" to "pulse",
            "Тряска" to "shake",
            "3D Поворот" to "flip",
            "Глитч" to "glitch",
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
            "Конфетти" to "confetti",
            "Молнии" to "lightning",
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
            setTextColor(if (active && (themeName == "vip_gold" || themeName == "arctic")) Color.BLACK else Color.WHITE)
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
            setTextColor(if (bgColor == Color.parseColor("#E5C158") || bgColor == Color.parseColor("#7DD3FC")) Color.BLACK else Color.WHITE)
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
                val btn = createKeyButton(n, n, 1f, false, true)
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
                val displayLabel = when {
                    key == "⇧" && isCapsLocked -> "⇪"
                    (isCaps || isCapsLocked) && !isSymbols && key.length == 1 -> key.uppercase()
                    else -> key
                }
                val isSpecial = key == "⇧" || key == "⌫"
                val weight = if (isSpecial) 1.3f else 1f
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
        val langBtn = createKeyButton("🌐", "🌐", 1.05f, true, false)
        val commaBtn = createKeyButton(",", ",", 0.9f, false, false)
        val spaceLabel = if (isRussian) "Русский ⇄" else "English ⇄"
        val spaceBtn = createKeyButton(" ", spaceLabel, 3.65f, false, false)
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
            if (keyId == "⇧") {
                btn.text = if (isCapsLocked) "⇪" else "⇧"
                btn.setTextColor(if (isCapsLocked || isCaps) getThemeAccent() else Color.WHITE)
            } else if (!isSymbols && keyId.length == 1 && keyId[0].isLetter()) {
                btn.text = if (isCaps || isCapsLocked) keyId.uppercase() else keyId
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
            "crimson" -> {
                val top = if (isSpecial) Color.parseColor("#45121B") else Color.parseColor("#291015")
                val bot = if (isSpecial) Color.parseColor("#26080E") else Color.parseColor("#17080B")
                val stroke = if (isSpecial) Color.parseColor("#EF4444") else Color.parseColor("#541D26")
                Triple(top, bot, stroke)
            }
            "ocean" -> {
                val top = if (isSpecial) Color.parseColor("#103252") else Color.parseColor("#0D2136")
                val bot = if (isSpecial) Color.parseColor("#081C30") else Color.parseColor
