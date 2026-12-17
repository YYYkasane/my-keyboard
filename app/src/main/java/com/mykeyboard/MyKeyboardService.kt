package com.mykeyboard

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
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

    private var cfg = KbConfig()
    private var isRussian = true
    private var isCaps = false
    private var isCapsLocked = false
    private var lastShiftTapTime = 0L
    private var isSymbols = false
    private var screenMode = "keyboard"
    private var paintMode = false
    private var selectedPaintColor = Color.parseColor("#D4AF37")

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
            val e = System.currentTimeMillis() - deleteStartTime
            handler.postDelayed(this, when { e < 500L -> 100L; e < 1000L -> 60L; e < 1500L -> 35L; else -> 18L })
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
        if (!::rootFrame.isInitialized) return
        try {
            cfg = KeyboardSettings.load(this)
            AutoCorrectEngine.loadUserDict(this)
            touchFxView.setWavePalette(cfg.wavePalette)
            effectView.setEffect(cfg.bgEffect)
            refreshThemeBackground()
            if (screenMode == "keyboard") {
                renderKeys()
                updateT9Bar()
            }
        } catch (_: Throwable) {}
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        isDeleting = false
        handler.removeCallbacks(deleteRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        isDeleting = false
        handler.removeCallbacks(deleteRunnable)
        try { toneGen?.release() } catch (_: Throwable) {}
    }

    override fun onCreateInputView(): View = try {
        cfg = KeyboardSettings.load(this)
        AutoCorrectEngine.loadUserDict(this)
        try { toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 75) } catch (_: Throwable) {}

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

        effectView = EffectOverlayView(this).apply { setEffect(cfg.bgEffect) }
        touchFxView = TouchWaveAndSwipeView(this).apply { setWavePalette(cfg.wavePalette) }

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
            addView(bgPhotoView); addView(keyboardContainer); addView(effectView)
            addView(touchFxView); addView(settingsScreen); addView(colorPickerScreen)
        }
        refreshThemeBackground()
        renderKeys()
        updateScreenVisibility()
        rootFrame
    } catch (t: Throwable) {
        createErrorView(t)
    }

    private fun createErrorView(t: Throwable): View {
        val msg = "${t::class.java.simpleName}: ${t.message}\n\n" +
            t.stackTrace.take(8).joinToString("\n") { "at ${it.className}.${it.methodName}:${it.lineNumber}" }
        return ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#1A0509"))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220))
            addView(TextView(this@MyKeyboardService).apply {
                text = "Ошибка MyKeyboard:\n$msg"
                setTextColor(Color.parseColor("#FCA5A5"))
                textSize = 12f
                setTextIsSelectable(true)
                setPadding(dp(12), dp(12), dp(12), dp(12))
            })
        }
    }

    private fun loadSafeBitmap(file: File): Bitmap? = try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > 1280 || opts.outHeight / sample > 1280) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: Throwable) { null }

    private fun refreshThemeBackground() {
        val customFile = File(filesDir, "custom_bg.jpg")
        val bmp = if (cfg.themeName == "custom" && customFile.exists()) loadSafeBitmap(customFile) else null
        if (bmp != null) {
            bgPhotoView.setImage(bmp)
            bgPhotoView.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
            keyboardContainer.setBackgroundColor(Color.argb(110, 0, 0, 0))
        } else {
            bgPhotoView.setImage(null)
            bgPhotoView.visibility = View.GONE
            val bgTheme = if (cfg.themeName == "custom") "vip_gold" else cfg.themeName
            keyboardContainer.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, KeyboardThemes.getBgColors(bgTheme))
        }
    }

    private fun onSettingsAction(kind: String) {
        when (kind) {
            "theme" -> { refreshThemeBackground(); renderKeys() }
            "gallery" -> try {
                startActivity(Intent(this, ThemePickerActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
            } catch (_: Throwable) {}
            "keys" -> renderKeys()
            "wave_palette" -> touchFxView.setWavePalette(cfg.wavePalette)
            "bg_effect" -> effectView.setEffect(cfg.bgEffect)
            "t9" -> updateT9Bar()
            "feedback" -> triggerFeedback(settingsScreen)
            "color" -> { screenMode = "color"; updateScreenVisibility() }
            "reset_all" -> {
                cfg = KeyboardSettings.load(this)
                touchFxView.setWavePalette(cfg.wavePalette)
                effectView.setEffect(cfg.bgEffect)
                refreshThemeBackground()
                renderKeys()
                updateT9Bar()
                KeyboardSettings.renderSettings(this, settingsScreen, cfg, ::onSettingsAction)
            }
            "close" -> { screenMode = "keyboard"; updateScreenVisibility() }
        }
    }

    private fun updateScreenVisibility() {
        keyboardContainer.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
        bgPhotoView.visibility = if (screenMode == "keyboard" && cfg.themeName == "custom" && bgPhotoView.hasImage()) View.VISIBLE else View.GONE
        effectView.visibility = if (screenMode == "keyboard" && cfg.bgEffect != "none") View.VISIBLE else View.GONE
        touchFxView.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
        settingsScreen.visibility = if (screenMode == "settings") View.VISIBLE else View.GONE
        colorPickerScreen.visibility = if (screenMode == "color") View.VISIBLE else View.GONE
        if (screenMode == "settings") KeyboardSettings.renderSettings(this, settingsScreen, cfg, ::onSettingsAction)
        if (screenMode == "color") KeyboardSettings.renderColorPicker(
            this, colorPickerScreen, selectedPaintColor,
            onColorPicked = { selectedPaintColor = it },
            onBack = { screenMode = "settings"; updateScreenVisibility() },
            onStartPaint = { paintMode = true; screenMode = "keyboard"; updateScreenVisibility() }
        )
        if (screenMode == "keyboard") { refreshThemeBackground(); updatePaintBar() }
        rootFrame.requestLayout()
    }

    private fun createTopBar(): LinearLayout {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(5)) }
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        suggestionContainer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        scroll.addView(suggestionContainer)
        bar.addView(scroll)
        bar.addView(KeyboardSettings.createChip(this, cfg.themeName, "✦ VIP", false) {
            paintMode = false; screenMode = "settings"; updateScreenVisibility()
        })
        return bar
    }

    private fun updateT9Bar(customList: List<String>? = null) {
        suggestionContainer.removeAllViews()
        if (!cfg.autoCorrectEnabled) return
        val current = getCurrentWord()
        val list = customList ?: AutoCorrectEngine.suggest(current, isRussian)
        if (customList == null && current.length >= 2 && list.isNotEmpty()) {
            suggestionContainer.addView(KeyboardSettings.createChip(this, cfg.themeName, "«$current»", false) {
                AutoCorrectEngine.learnWord(this, current)
                currentInputConnection?.commitText(" ", 1)
                updateT9Bar(emptyList())
            })
        }
        val autoTarget = if (customList == null) AutoCorrectEngine.autoCorrect(current, isRussian) else null
        for ((idx, s) in list.withIndex()) {
            suggestionContainer.addView(KeyboardSettings.createChip(this, cfg.themeName, s, idx == 0 && autoTarget != null && s == autoTarget) { replaceCurrentWord(s) })
        }
    }

    private fun getCurrentWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(28, 0)?.toString() ?: return ""
        val sb = StringBuilder()
        for (i in before.length - 1 downTo 0) { if (before[i].isLetter()) sb.append(before[i]) else break }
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
        if (!ic.getSelectedText(0).isNullOrEmpty()) ic.commitText("", 1) else ic.deleteSurroundingText(1, 0)
    }

    private fun updatePaintBar() {
        paintBottomBar.removeAllViews()
        if (!paintMode) { paintBottomBar.visibility = View.GONE; return }
        paintBottomBar.visibility = View.VISIBLE
        paintBottomBar.addView(View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(selectedPaintColor); setStroke(dp(2), Color.WHITE) }
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { setMargins(dp(4), 0, dp(8), 0) }
        })
        paintBottomBar.addView(KeyboardSettings.createActionButton(this, "Цвет", Color.parseColor("#27272A"), Color.parseColor("#52525B")) {
            screenMode = "color"; updateScreenVisibility()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(3), 0, dp(3), 0) } })
        paintBottomBar.addView(KeyboardSettings.createActionButton(this, "Готово", Color.parseColor("#16A34A"), Color.parseColor("#4ADE80")) {
            paintMode = false; updatePaintBar()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(44), 1.5f).apply { setMargins(dp(3), 0, dp(3), 0) } })
    }

    private fun renderKeys() {
        keysContainer.removeAllViews()
        activeButtons.clear()
        if (!isSymbols) {
            val numLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply { setMargins(0, dp(1), 0, dp(2)) }
            }
            for (n in numRow) { val b = createKeyButton(n, n, 1f, false, true); activeButtons.add(n to b); numLayout.addView(b) }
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
                val b = createKeyButton(key, display, if (isSpec) 1.05f else 1f, isSpec, false)
                activeButtons.add(key to b); rowLayout.addView(b)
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
        for ((id, lbl, wf) in bItems) { val b = createKeyButton(id, lbl, wf.first, wf.second, false); activeButtons.add(id to b); bottomRow.addView(b) }
        keysContainer.addView(bottomRow)
    }

    private fun updateLabelsOnly() {
        for ((keyId, btn) in activeButtons) {
            if (keyId == "⇧") btn.text = if (isCapsLocked) "⇪" else if (isCaps) "⬆" else "⇧"
            else if (!isSymbols && keyId.length == 1 && keyId[0].isLetter()) btn.text = if (isCaps) keyId.uppercase() else keyId
        }
    }

    private fun findLetterAt(rootX: Float, rootY: Float): String? {
        val loc = IntArray(2); val rootLoc = IntArray(2); rootFrame.getLocationOnScreen(rootLoc)
        for ((keyId, btn) in activeButtons) {
            if (keyId.length != 1 || !keyId[0].isLetter()) continue
            btn.getLocationOnScreen(loc)
            val bx = (loc[0] - rootLoc[0]).toFloat(); val by = (loc[1] - rootLoc[1]).toFloat()
            if (rootX >= bx && rootX <= bx + btn.width && rootY >= by && rootY <= by + btn.height) return keyId
        }
        return null
    }

    private fun toRootCoords(v: View, x: Float, y: Float): Pair<Float, Float> {
        val vLoc = IntArray(2); val rLoc = IntArray(2); v.getLocationOnScreen(vLoc); rootFrame.getLocationOnScreen(rLoc)
        return (vLoc[0] - rLoc[0] + x) to (vLoc[1] - rLoc[1] + y)
    }

    private fun createKeyButton(keyId: String, label: String, weight: Float, isSpecial: Boolean, isNumberRow: Boolean): Button {
        val (defTop, defBot, defStroke) = KeyboardThemes.getKeyColors(cfg.themeName, isSpecial)
        val saved = KeyboardSettings.getKeyColor(this, keyId)
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(saved ?: defTop, if (saved != null) KeyboardThemes.blend(saved, Color.BLACK, 0.25f) else defBot)
        ).apply { cornerRadius = dp(8).toFloat(); setStroke(1, defStroke) }
        val textColor = when {
            keyId == " " -> if (cfg.themeName == "arctic") Color.parseColor("#475569") else Color.parseColor("#A1A1AA")
            cfg.themeName == "arctic" && saved == null -> Color.parseColor("#0F172A")
            else -> Color.WHITE
        }

        val btn = Button(this).apply {
            text = label; isAllCaps = false; stateListAnimator = null; isHapticFeedbackEnabled = true
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, when { keyId == " " -> 14f; isNumberRow -> 18f; cfg.fontStyle == "minecraft" -> 19f; else -> 23f })
            gravity = Gravity.CENTER; background = bg; setPadding(0, 0, 0, 0)
            KeyboardThemes.applyFont(this, cfg.fontStyle)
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
                        val cur = KeyboardSettings.getKeyColor(this, keyId) ?: defTop
                        playPressEffect(v, bg, cur, if (KeyboardSettings.getKeyColor(this, keyId) != null) KeyboardThemes.blend(cur, Color.BLACK, 0.25f) else defBot, defStroke, rx, ry)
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
                        swipeActive = false; swipeStartX = rx; swipeStartY = ry; swipeBuffer.clear(); swipeBuffer.append(keyId); triggerFeedback(v)
                        val cur = KeyboardSettings.getKeyColor(this, keyId) ?: defTop
                        playPressEffect(v, bg, cur, if (KeyboardSettings.getKeyColor(this, keyId) != null) KeyboardThemes.blend(cur, Color.BLACK, 0.25f) else defBot, defStroke, rx, ry)
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!swipeActive && hypot(rx - swipeStartX, ry - swipeStartY) > dp(14)) { swipeActive = true; touchFxView.startTrail(swipeStartX, swipeStartY) }
                        if (swipeActive) { touchFxView.addTrailPoint(rx, ry); val ch = findLetterAt(rx, ry); if (ch != null && (swipeBuffer.isEmpty() || swipeBuffer.last().toString() != ch)) swipeBuffer.append(ch) }
                        return@setOnTouchListener true
                    }
                    MotionEvent.ACTION_CANCEL -> { touchFxView.clearTrail(); swipeActive = false; return@setOnTouchListener true }
                    MotionEvent.ACTION_UP -> {
                        if (swipeActive) {
                            touchFxView.clearTrail(); swipeActive = false
                            val matches = AutoCorrectEngine.matchSwipe(swipeBuffer.toString(), isRussian)
                            if (matches.isNotEmpty()) {
                                val ic = currentInputConnection; val before = ic?.getTextBeforeCursor(1, 0)?.toString() ?: ""
                                val prefix = if (before.isNotEmpty() && !before[0].isWhitespace()) " " else ""
                                ic?.commitText("$prefix${if (isCaps) matches[0].replaceFirstChar { it.uppercase() } else matches[0]} ", 1)
                                if (isCaps && !isCapsLocked) { isCaps = false; updateLabelsOnly() }
                                updateT9Bar(matches.drop(1))
                            }
                        } else handleKey(keyId)
                        return@setOnTouchListener true
                    }
                }
            }
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    triggerFeedback(v)
                    if (paintMode) {
                        KeyboardSettings.saveKeyColor(this, keyId, selectedPaintColor)
                        val dark = KeyboardThemes.blend(selectedPaintColor, Color.BLACK, 0.25f)
                        bg.colors = intArrayOf(selectedPaintColor, dark)
                        playPressEffect(v, bg, selectedPaintColor, dark, defStroke, rx, ry)
                        return@setOnTouchListener true
                    }
                    val cur = KeyboardSettings.getKeyColor(this, keyId) ?: defTop
                    playPressEffect(v, bg, cur, if (KeyboardSettings.getKeyColor(this, keyId) != null) KeyboardThemes.blend(cur, Color.BLACK, 0.25f) else defBot, defStroke, rx, ry)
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
        if (cfg.waveEnabled) touchFxView.triggerWave(rx, ry)
        if (cfg.pressAnim == "none") return
        when (cfg.pressAnim) {
            "rainbow" -> ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 420L
                addUpdateListener { a -> val r = Color.HSVToColor(floatArrayOf(a.animatedValue as Float, 0.9f, 1f)); bg.colors = intArrayOf(r, KeyboardThemes.blend(r, Color.BLACK, 0.2f)); bg.setStroke(dp(2), Color.WHITE) }
                addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(1, baseStroke) } })
            }.start()
            "neon", "gold" -> {
                val c0 = if (cfg.pressAnim == "gold") Color.parseColor("#FACC15") else KeyboardThemes.getAccent(cfg.themeName)
                ValueAnimator.ofArgb(c0, baseTop).apply {
                    duration = 320L
                    addUpdateListener { a -> val c = a.animatedValue as Int; bg.colors = intArrayOf(c, KeyboardThemes.blend(c, Color.BLACK, 0.25f)); bg.setStroke(dp(2), c0) }
                    addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(1, baseStroke) } })
                }.start()
            }
            "glitch" -> {
                bg.colors = intArrayOf(Color.CYAN, Color.MAGENTA); bg.setStroke(dp(2), Color.WHITE)
                handler.postDelayed({ bg.colors = intArrayOf(baseTop, baseBot); bg.setStroke(1, baseStroke) }, 140L)
            }
            else -> ValueAnimator.ofArgb(KeyboardThemes.blend(baseTop, Color.WHITE, 0.32f), baseTop).apply {
                duration = 220L; addUpdateListener { bg.colors = intArrayOf(it.animatedValue as Int, baseBot) }
                addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(animation: Animator) { bg.colors = intArrayOf(baseTop, baseBot) } })
            }.start()
        }
        v.animate().cancel(); v.rotation = 0f; v.rotationY = 0f; v.translationX = 0f
        when (cfg.pressAnim) {
            "smooth", "rainbow", "neon", "gold" -> { v.scaleX = 0.84f; v.scaleY = 0.84f; v.animate().scaleX(1f).scaleY(1f).setDuration(200L).setInterpolator(DecelerateInterpolator()).start() }
            "bounce" -> { v.scaleX = 0.74f; v.scaleY = 0.74f; v.animate().scaleX(1f).scaleY(1f).setDuration(280L).setInterpolator(OvershootInterpolator(3f)).start() }
            "jelly" -> { v.scaleX = 1.30f; v.scaleY = 0.72f; v.animate().scaleX(1f).scaleY(1f).setDuration(300L).setInterpolator(OvershootInterpolator(3.5f)).start() }
            "flip" -> { v.rotationY = -70f; v.animate().rotationY(0f).setDuration(260L).setInterpolator(DecelerateInterpolator()).start() }
            "shake", "glitch" -> { v.translationX = dp(6).toFloat(); v.animate().translationX(0f).setDuration(170L).setInterpolator(OvershootInterpolator(6f)).start() }
            "pop" -> { v.scaleX = 1.36f; v.scaleY = 1.36f; v.alpha = 0.55f; v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220L).setInterpolator(DecelerateInterpolator()).start() }
        }
    }

    private fun triggerFeedback(v: View?) {
        if (cfg.vibroMode != "off") {
            val ms = when (cfg.vibroMode) { "light" -> 18L; "strong" -> 50L; else -> 30L }
            val amp = when (cfg.vibroMode) { "light" -> 120; "strong" -> 255; else -> 200 }
            var ok = false
            try {
                val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
                if (vib.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) vib.vibrate(VibrationEffect.createOneShot(ms, amp), VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_TOUCH).build())
                    else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) @Suppress("DEPRECATION") vib.vibrate(VibrationEffect.createOneShot(ms, amp), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                    else @Suppress("DEPRECATION") vib.vibrate(ms)
                    ok = true
                }
            } catch (_: Throwable) {}
            if (!ok) v?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
        }
        if (cfg.soundMode != "off") {
            try {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                when (cfg.soundMode) { "standard" -> am.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 1f); "click" -> am.playSoundEffect(AudioManager.FX_KEY_CLICK, 1f); "soft" -> toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 18) }
            } catch (_: Throwable) {}
        }
    }

    private fun handleKey(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "123" -> { isSymbols = !isSymbols; handler.postDelayed({ renderKeys() }, 90L) }
            "🌐" -> { isSymbols = false; isRussian = !isRussian; handler.postDelayed({ renderKeys() }, 90L) }
            " " -> {
                if (cfg.autoCorrectEnabled) { val fixed = AutoCorrectEngine.autoCorrect(getCurrentWord(), isRussian); if (fixed != null) { replaceCurrentWord(fixed); return } }
                ic.commitText(" ", 1); updateT9Bar()
            }
            "↵" -> { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)); updateT9Bar() }
            "⇧" -> { val now = System.currentTimeMillis(); if (isCapsLocked) { isCapsLocked = false; isCaps = false } else if (isCaps && (now - lastShiftTapTime) < 400L) { isCapsLocked = true; isCaps = true } else isCaps = !isCaps; lastShiftTapTime = now; updateLabelsOnly() }
            else -> { ic.commitText(if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key, 1); if (isCaps && !isCapsLocked) { isCaps = false; updateLabelsOnly() }; updateT9Bar() }
        }
    }

    private fun dp(value: Int): Int = KeyboardSettings.dp(this, value)
}
