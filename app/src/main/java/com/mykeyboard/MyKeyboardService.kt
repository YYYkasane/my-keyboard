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

    private var isRussian = true; private var isCaps = false; private var isCapsLocked = false
    private var lastShiftTapTime = 0L; private var isSymbols = false; private var screenMode = "keyboard"
    private var paintMode = false; private var selectedPaintColor = Color.parseColor("#D4AF37")
    private var pressAnim = "rainbow"; private var waveEnabled = true; private var wavePalette = "cyan_green"
    private var bgEffect = "none"; private var fontStyle = "lux_light"; private var vibroMode = "medium"
    private var soundMode = "standard"; private var themeName = "vip_gold"; private var autoCorrectEnabled = true

    private lateinit var rootFrame: KeyboardRootFrame; private lateinit var bgPhotoView: BackgroundImageView
    private lateinit var keyboardContainer: LinearLayout; private lateinit var suggestionContainer: LinearLayout
    private lateinit var keysContainer: LinearLayout; private lateinit var paintBottomBar: LinearLayout
    private lateinit var settingsScreen: LinearLayout; private lateinit var colorPickerScreen: LinearLayout
    private lateinit var effectView: EffectOverlayView; private lateinit var touchFxView: TouchWaveAndSwipeView

    private val activeButtons = mutableListOf<Pair<String, Button>>()
    private var toneGen: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var deleteStartTime = 0L; private var isDeleting = false
    private var swipeActive = false; private var swipeStartX = 0f; private var swipeStartY = 0f
    private val swipeBuffer = StringBuilder()

    private val deleteRunnable = object : Runnable {
        override fun run() {
            if (!isDeleting) return
            deleteSelectionOrChar(); triggerFeedback(null); updateT9Bar()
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
            loadPrefs(); AutoCorrectEngine.loadUserDict(this); refreshThemeBackground()
            if (screenMode == "keyboard") { renderKeys(); updateT9Bar() }
        } catch (t: Throwable) {
            setInputView(createErrorView("onStartInputView", t))
        }
    }

    override fun onDestroy() { super.onDestroy(); try { toneGen?.release() } catch (_: Exception) {} }

    override fun onCreateInputView(): View {
        return try {
            loadPrefs(); AutoCorrectEngine.loadUserDict(this)
            try { toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 75) } catch (_: Exception) {}

            bgPhotoView = BackgroundImageView(this)
            keyboardContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(0, dp(4), 0, dp(10))
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            }
            keyboardContainer.addView(createTopBar())
            keysContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            keyboardContainer.addView(keysContainer)

            paintBottomBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                visibility = View.GONE; setPadding(dp(4), dp(8), dp(4), dp(2))
            }
            keyboardContainer.addView(paintBottomBar)

            effectView = EffectOverlayView(this).apply { setEffect(bgEffect) }
            touchFxView = TouchWaveAndSwipeView(this).apply { setWavePalette(wavePalette) }

            settingsScreen = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(dp(12), dp(12), dp(12), dp(14))
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            }
            colorPickerScreen = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#0A0A0F"))
                visibility = View.GONE; setPadding(dp(12), dp(10), dp(12), dp(14))
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            }

            rootFrame = KeyboardRootFrame(this, keyboardContainer, bgPhotoView, effectView, touchFxView).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                addView(bgPhotoView); addView(keyboardContainer); addView(effectView)
                addView(touchFxView); addView(settingsScreen); addView(colorPickerScreen)
            }
            refreshThemeBackground(); renderKeys(); updateScreenVisibility()
            rootFrame
        } catch (t: Throwable) {
            createErrorView("onCreateInputView", t)
        }
    }

    private fun createErrorView(where: String, t: Throwable): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#1A0505"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val tv = TextView(this).apply {
            text = "ОШИБКА в $where:\n${t.javaClass.simpleName}: ${t.message}\n\n${t.stackTraceToString().take(800)}"
            setTextColor(Color.parseColor("#FCA5A5")); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(180))
            addView(tv)
        }
        val resetBtn = Button(this).apply {
            text = "Сбросить настройки и перезапустить"
            setOnClickListener {
                getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE).edit().clear().apply()
                File(filesDir, "custom_bg.jpg").delete()
                setInputView(onCreateInputView())
            }
        }
        box.addView(scroll); box.addView(resetBtn)
        return box
    }

    private fun refreshThemeBackground() {
        try {
            val customFile = File(filesDir, "custom_bg.jpg")
            if (themeName == "custom" && customFile.exists()) {
                bgPhotoView.setImage(BitmapFactory.decodeFile(customFile.absolutePath))
                bgPhotoView.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
                keyboardContainer.setBackgroundColor(Color.argb(110, 0, 0, 0))
            } else {
                bgPhotoView.setImage(null); bgPhotoView.visibility = View.GONE
                keyboardContainer.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, KeyboardThemes.getBgColors(themeName))
            }
        } catch (_: Throwable) {
            bgPhotoView.setImage(null); bgPhotoView.visibility = View.GONE
            keyboardContainer.setBackgroundColor(Color.parseColor("#0B0A0D"))
        }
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
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(5)) }
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }
        suggestionContainer = LinearLayout(this).apply {
