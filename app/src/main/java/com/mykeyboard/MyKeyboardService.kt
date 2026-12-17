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
            if (screenMode == "keyboard") { renderKeys(); updateT9Bar() }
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

        bgPhotoView = BackgroundImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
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

        effectView = EffectOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            setEffect(cfg.bgEffect)
        }
        touchFxView = TouchWaveAndSwipeView(this).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            setWavePalette(cfg.wavePalette)
        }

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
            "gallery" -> try { startActivity(Intent(this, ThemePickerActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) } catch (_: Throwable) {}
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
                refreshThemeBackground(); renderKeys(); updateT9Bar()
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
        scroll.addView(suggestionContainer); bar.addView(scroll)
        bar.addView(KeyboardSettings.createChip(this, cfg.themeName, "✦ VIP", false) { paintMode = false; screenMode = "settings"; updateScreenVisibility() })
        return bar
    }

    private fun updateT9Bar(customList: List<String>? = null
