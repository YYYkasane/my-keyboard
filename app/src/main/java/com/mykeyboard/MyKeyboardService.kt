package com.mykeyboard

import android.animation.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.media.*
import android.os.*
import android.util.TypedValue
import android.view.*
import android.view.animation.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

class MyKeyboardService : InputMethodService() {

    private val mp = ViewGroup.LayoutParams.MATCH_PARENT
    private val wc = ViewGroup.LayoutParams.WRAP_CONTENT
    private var cfg = KbConfig()
    private var isRussian = true; private var isCaps = false; private var isCapsLocked = false
    private var lastShiftTap = 0L; private var isSymbols = false; private var screenMode = "keyboard"
    private var paintMode = false; private var paintColor = Color.parseColor("#D4AF37")

    private lateinit var rootFrame: KeyboardRootFrame; private lateinit var bgPhotoView: BackgroundImageView
    private lateinit var keyboardContainer: LinearLayout; private lateinit var suggestionContainer: LinearLayout
    private lateinit var keysContainer: LinearLayout; private lateinit var paintBottomBar: LinearLayout
    private lateinit var settingsScreen: LinearLayout; private lateinit var colorPickerScreen: LinearLayout
    private lateinit var effectView: EffectOverlayView; private lateinit var touchFxView: TouchWaveAndSwipeView

    private val activeButtons = mutableListOf<Pair<String, Button>>()
    private var toneGen: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var delStart = 0L; private var isDeleting = false
    private var swipeActive = false; private var swipeX = 0f; private var swipeY = 0f
    private val swipeBuf = StringBuilder()

    private val deleteRunnable = object : Runnable {
        override fun run() {
            if (!isDeleting) return
            deleteChar(); triggerFeedback(null); updateT9Bar()
            val e = System.currentTimeMillis() - delStart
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

    private fun lp(w: Int, h: Int, wt: Float = 0f, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0) =
        LinearLayout.LayoutParams(w, h, wt).apply { setMargins(l, t, r, b) }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!::rootFrame.isInitialized) return
        try {
            cfg = KeyboardSettings.load(this); AutoCorrectEngine.loadUserDict(this)
            touchFxView.setWavePalette(cfg.wavePalette); effectView.setEffect(cfg.bgEffect)
            refreshThemeBackground()
            if (screenMode == "keyboard") { renderKeys(); updateT9Bar() }
        } catch (_: Throwable) {}
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput); isDeleting = false; handler.removeCallbacks(deleteRunnable)
    }

    override fun onDestroy() {
        super.onDestroy(); isDeleting = false; handler.removeCallbacks(deleteRunnable)
        try { toneGen?.release() } catch (_: Throwable) {}
    }

    override fun onCreateInputView(): View = try {
        cfg = KeyboardSettings.load(this); AutoCorrectEngine.loadUserDict(this)
        try { toneGen = ToneGenerator(AudioManager.STREAM_SYSTEM, 75) } catch (_: Throwable) {}

        bgPhotoView = BackgroundImageView(this).apply { layoutParams = FrameLayout.LayoutParams(mp, mp) }
        keyboardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(4), 0, dp(10))
            layoutParams = FrameLayout.LayoutParams(mp, wc)
        }
        keyboardContainer.addView(createTopBar())
        keysContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        keyboardContainer.addView(keysContainer)
        paintBottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE; setPadding(dp(4), dp(8), dp(4), dp(2))
        }
        keyboardContainer.addView(paintBottomBar)

        effectView = EffectOverlayView(this).apply { layoutParams = FrameLayout.LayoutParams(mp, mp); setEffect(cfg.bgEffect) }
        touchFxView = TouchWaveAndSwipeView(this).apply { layoutParams = FrameLayout.LayoutParams(mp, mp); setWavePalette(cfg.wavePalette) }
        settingsScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setPadding(dp(12), dp(12), dp(12), dp(14)); layoutParams = FrameLayout.LayoutParams(mp, wc)
        }
        colorPickerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#0A0A0F"))
            visibility = View.GONE; setPadding(dp(12), dp(10), dp(12), dp(14)); layoutParams = FrameLayout.LayoutParams(mp, wc)
        }
        rootFrame = KeyboardRootFrame(this, keyboardContainer, bgPhotoView, effectView, touchFxView).apply {
            layoutParams = ViewGroup.LayoutParams(mp, wc)
            addView(bgPhotoView); addView(keyboardContainer); addView(effectView)
            addView(touchFxView); addView(settingsScreen); addView(colorPickerScreen)
        }
        refreshThemeBackground(); renderKeys(); updateScreenVisibility()
        rootFrame
    } catch (t: Throwable) { createErrorView(t) }

    private fun createErrorView(t: Throwable): View {
        val msg = "${t::class.java.simpleName}: ${t.message}\n\n" +
            t.stackTrace.take(8).joinToString("\n") { "at ${it.className}.${it.methodName}:${it.lineNumber}" }
        return ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#1A0509")); layoutParams = ViewGroup.LayoutParams(mp, dp(220))
            addView(TextView(this@MyKeyboardService).apply {
                text = "Ошибка MyKeyboard:\n$msg"; setTextColor(Color.parseColor("#FCA5A5"))
                textSize = 12f; setTextIsSelectable(true); setPadding(dp(12), dp(12), dp(12), dp(12))
            })
        }
    }

    private fun loadSafeBitmap(file: File): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, o)
        var s = 1; while (o.outWidth / s > 1280 || o.outHeight / s > 1280) s *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
    } catch (_: Throwable) { null }

    private fun refreshThemeBackground() {
        val f = File(filesDir, "custom_bg.jpg")
        val bmp = if (cfg.themeName == "custom" && f.exists()) loadSafeBitmap(f) else null
        if (bmp != null) {
            bgPhotoView.setImage(bmp); bgPhotoView.visibility = if (screenMode == "keyboard") View.VISIBLE else View.GONE
            keyboardContainer.setBackgroundColor(Color.argb(110, 0, 0, 0))
        } else {
            bgPhotoView.setImage(null); bgPhotoView.visibility = View.GONE
            val t = if (cfg.themeName == "custom") "vip_gold" else cfg.themeName
            keyboardContainer.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, KeyboardThemes.getBgColors(t))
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
                cfg = KeyboardSettings.load(this); touchFxView.setWavePalette(cfg.wavePalette)
                effectView.setEffect(cfg.bgEffect); refreshThemeBackground(); renderKeys(); updateT9Bar()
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
            this, colorPickerScreen, paintColor, { paintColor = it },
            { screenMode = "settings"; updateScreenVisibility() },
            { paintMode = true; screenMode = "keyboard"; updateScreenVisibility() }
        )
        if (screenMode == "keyboard") { refreshThemeBackground(); updatePaintBar() }
        rootFrame.requestLayout()
    }

    private fun createTopBar(): LinearLayout {
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(5)) }
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutParams = lp(0, wc, 1f) }
        suggestionContainer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        scroll.addView(suggestionContainer); bar.addView(scroll)
        bar.addView(KeyboardSettings.createChip(this, cfg.themeName, "✦ VIP", false) { paintMode = false; screenMode = "settings"; updateScreenVisibility() })
        return bar
    }

    private fun updateT9Bar(customList: List<String>? = null) {
        suggestionContainer.removeAllViews()
        if (!cfg.autoCorrectEnabled) return
        val cur = getCurrentWord(); val list = customList ?: AutoCorrectEngine.suggest(cur, isRussian)
        if (customList == null && cur.length >= 2 && list.isNotEmpty()) {
            suggestionContainer.addView(KeyboardSettings.createChip(this, cfg.themeName, "«$cur»", false) {
                AutoCorrectEngine.learnWord(this, cur); currentInputConnection?.commitText(" ", 1); updateT9Bar(emptyList())
            })
        }
        val auto = if (customList == null) AutoCorrectEngine.autoCorrect(cur, isRussian) else null
        for ((i, s) in list.withIndex()) {
            suggestionContainer.addView(KeyboardSettings.createChip(this, cfg.themeName, s, i == 0 && auto != null && s == auto) { replaceWord(s) })
        }
    }

    private fun getCurrentWord(): String {
        val b = currentInputConnection?.getTextBeforeCursor(28, 0)?.toString() ?: return ""
        val sb = StringBuilder()
        for (i in b.length - 1 downTo 0) { if (b[i].isLetter()) sb.append(b[i]) else break }
        return sb.reverse().toString()
    }

    private fun replaceWord(rep: String) {
        val ic = currentInputConnection ?: return; val w = getCurrentWord()
        val out = if (w.isNotEmpty() && w[0].isUpperCase()) rep.replaceFirstChar { it.uppercase() } else rep
        if (w.isNotEmpty()) ic.deleteSurroundingText(w.length, 0)
        ic.commitText("$out ", 1); updateT9Bar(emptyList())
    }

    private fun deleteChar() {
        val ic = currentInputConnection ?: return
        if (!ic.getSelectedText(0).isNullOrEmpty()) ic.commitText("", 1) else ic.deleteSurroundingText(1, 0)
    }

    private fun updatePaintBar() {
        paintBottomBar.removeAllViews()
        if (!paintMode) { paintBottomBar.visibility = View.GONE; return }
        paintBottomBar.visibility = View.VISIBLE
        paintBottomBar.addView(View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(paintColor); setStroke(dp(2), Color.WHITE) }
            layoutParams = lp(dp(32), dp(32), 0f, dp(4), 0, dp(8), 0)
        })
        paintBottomBar.addView(KeyboardSettings.createActionButton(this, "Цвет", Color.parseColor("#27272A"), Color.parseColor("#52525B")) {
            screenMode = "color"; updateScreenVisibility()
        }.apply { layoutParams = lp(0, dp(44), 1f, dp(3), 0, dp(3), 0) })
        paintBottomBar.addView(KeyboardSettings.createActionButton(this, "Готово", Color.parseColor("#16A34A"), Color.parseColor("#4ADE80")) {
            paintMode = false; updatePaintBar()
        }.apply { layoutParams = lp(0, dp(44), 1.5f, dp(3), 0, dp(3), 0) })
    }

    private fun renderKeys() {
        keysContainer.removeAllViews(); activeButtons.clear()
        if (!isSymbols) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = lp(mp, dp(48), 0f, 0, dp(1), 0, dp(2)) }
            for (n in numRow) createKeyButton(n, n, 1f, false, true).also { activeButtons.add(n to it); row.addView(it) }
            keysContainer.addView(row)
        }
        val rows = when { isSymbols -> symRows; isRussian -> ruRows; else -> enRows }
        for (r in rows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = lp(mp, dp(68), 0f, 0, dp(1), 0, dp(1)) }
            for (k in r) {
                val lbl = when { k == "⇧" -> if (isCapsLocked) "⇪" else if (isCaps) "⬆" else "⇧"; k.length == 1 && !isSymbols -> if (isCaps) k.uppercase() else k; else -> k }
                val sp = k == "⇧" || k == "⌫"
                createKeyButton(k, lbl, if (sp) 1.05f else 1f, sp, false).also { activeButtons.add(k to it); row.addView(it) }
            }
            keysContainer.addView(row)
        }
        val bot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = lp(mp, dp(62), 0f, 0, dp(2), 0, dp(2)) }
        listOf(
            Triple("123", if (isSymbols) "АБВ" else "123", 1.2f to true), Triple("🌐", "🌐", 1f to true),
            Triple(",", ",", 0.9f to false), Triple(" ", if (isRussian) "Русский ⇄" else "English ⇄", 3.8f to false),
            Triple(".", ".", 0.9f to false), Triple("↵", "↵", 1.4f to true)
        ).forEach { (id, lbl, wf) -> createKeyButton(id, lbl, wf.first, wf.second, false).also { activeButtons.add(id to it); bot.addView(it) } }
        keysContainer.addView(bot)
    }

    private fun updateLabelsOnly() {
        for ((k, btn) in activeButtons) {
            if (k == "⇧") btn.text = if (isCapsLocked) "⇪" else if (isCaps) "⬆" else "⇧"
            else if (!isSymbols && k.length == 1 && k[0].isLetter()) btn.text = if (isCaps) k.uppercase() else k
        }
    }

    private fun findLetterAt(rx: Float, ry: Float): String? {
        val loc = IntArray(2); val rLoc = IntArray(2); rootFrame.getLocationOnScreen(rLoc)
        for ((k, b) in activeButtons) {
            if (k.length != 1 || !k[0].isLetter()) continue
            b.getLocationOnScreen(loc)
            val bx = (loc[0] - rLoc[0]).toFloat(); val by = (loc[1] - rLoc[1]).toFloat()
            if (rx >= bx && rx <= bx + b.width && ry >= by && ry <= by + b.height) return k
        }
        return null
    }

    private fun toRoot(v: View, x: Float, y: Float): Pair<Float, Float> {
        val vL = IntArray(2); val rL = IntArray(2); v.getLocationOnScreen(vL); rootFrame.getLocationOnScreen(rL)
        return (vL[0] - rL[0] + x) to (vL[1] - rL[1] + y)
    }

    private fun createKeyButton(keyId: String, label: String, weight: Float, isSpec: Boolean, isNum: Boolean): Button {
        val (dTop, dBot, dStr) = KeyboardThemes.getKeyColors(cfg.themeName, isSpec)
        val saved = KeyboardSettings.getKeyColor(this, keyId)
        val bg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(saved ?: dTop, if (saved != null) KeyboardThemes.blend(saved, Color.BLACK, 0.25f) else dBot)).apply {
            cornerRadius = dp(8).toFloat(); setStroke(1, dStr)
        }
        val tc = when { keyId == " " -> if (cfg.themeName == "arctic") Color.parseColor("#475569") else Color.parseColor("#A1A1AA"); cfg.themeName == "arctic" && saved == null -> Color.parseColor("#0F172A"); else -> Color.WHITE }
        val btn = Button(this).apply {
            text = label; isAllCaps = false; stateListAnimator = null; isHapticFeedbackEnabled = true; setTextColor(tc)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, when { keyId == " " -> 14f; isNum -> 18f; cfg.fontStyle == "minecraft" -> 19f; else -> 23f })
            gravity = Gravity.CENTER; background = bg; setPadding(0, 0, 0, 0); KeyboardThemes.applyFont(this, cfg.fontStyle)
            layoutParams = lp(0, mp, weight, 1, 0, 1, 0)
        }
        val isLetter = !isSymbols && keyId.length == 1 && keyId[0].isLetter()
        var spX = 0f; var spSwiped = false

        fun pressFx(v: View, rx: Float, ry: Float) {
            val c = KeyboardSettings.getKeyColor(this, keyId)
            playPressEffect(v, bg, c ?: dTop, if (c != null) KeyboardThemes.blend(c, Color.BLACK, 0.25f) else dBot, dStr, rx, ry)
        }

        btn.setOnTouchListener { v, ev ->
            val (rx, ry) = toRoot(v, ev.x, ev.y)
            if (keyId == " " && !paintMode) {
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { spX = ev.x; spSwiped = false; pressFx(v, rx, ry) }
                    MotionEvent.ACTION_MOVE -> if (!spSwiped && abs(ev.x - spX) > dp(38)) { spSwiped = true; triggerFeedback(v); isSymbols = false; isRussian = !isRussian; renderKeys() }
                    MotionEvent.ACTION_UP -> if (!spSwiped) { triggerFeedback(v); handleKey(" ") }
                }
                return@setOnTouchListener true
            }
            if (isLetter && !paintMode) {
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> { swipeActive = false; swipeX = rx; swipeY = ry; swipeBuf.clear(); swipeBuf.append(keyId); triggerFeedback(v); pressFx(v, rx, ry) }
                    MotionEvent.ACTION_MOVE -> {
                        if (!swipeActive && hypot(rx - swipeX, ry - swipeY) > dp(14)) { swipeActive = true; touchFxView.startTrail(swipeX, swipeY) }
                        if (swipeActive) { touchFxView.addTrailPoint(rx, ry); val ch = findLetterAt(rx, ry); if (ch != null && (swipeBuf.isEmpty() || swipeBuf.last().toString() != ch)) swipeBuf.append(ch) }
                    }
                    MotionEvent.ACTION_CANCEL -> { touchFxView.clearTrail(); swipeActive = false }
                    MotionEvent.ACTION_UP -> {
                        if (swipeActive) {
                            touchFxView.clearTrail(); swipeActive = false
                            val m = AutoCorrectEngine.matchSwipe(swipeBuf.toString(), isRussian)
                            if (m.isNotEmpty()) {
                                val ic = currentInputConnection; val bf = ic?.getTextBeforeCursor(1, 0)?.toString() ?: ""
                                val pre = if (bf.isNotEmpty() && !bf[0].isWhitespace()) " " else ""
                                ic?.commitText("$pre${if (isCaps) m[0].replaceFirstChar { it.uppercase() } else m[0]} ", 1)
                                if (isCaps && !isCapsLocked) { isCaps = false; updateLabelsOnly() }
                                updateT9Bar(m.drop(1))
                            }
                        } else handleKey(keyId)
                    }
                }
                return@setOnTouchListener true
            }
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    triggerFeedback(v)
                    if (paintMode) {
                        KeyboardSettings.saveKeyColor(this, keyId, paintColor)
                        val dark = KeyboardThemes.blend(paintColor, Color.BLACK, 0.25f)
                        bg.colors = intArrayOf(paintColor, dark); playPressEffect(v, bg, paintColor, dark, dStr, rx, ry)
                        return@setOnTouchListener true
                    }
                    pressFx(v, rx, ry)
                    if (keyId == "⌫") { isDeleting = true; delStart = System.currentTimeMillis(); deleteChar(); updateT9Bar(); handler.removeCallbacks(deleteRunnable); handler.postDelayed(deleteRunnable, 100L) }
                    else handleKey(keyId)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (keyId == "⌫") { isDeleting = false; handler.removeCallbacks(deleteRunnable) }; true }
                else -> false
            }
        }
        return btn
    }

    private fun playPressEffect(v: View, bg: GradientDrawable, bTop: Int, bBot: Int, bStr: Int, rx: Float, ry: Float) {
        if (cfg.waveEnabled) touchFxView.triggerWave(rx, ry)
        if (cfg.pressAnim == "none") return
        val reset = object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { bg.colors = intArrayOf(bTop, bBot); bg.setStroke(1, bStr) } }
        when (cfg.pressAnim) {
            "rainbow" -> ValueAnimator.ofFloat(0f, 360f).apply {
                duration = 420L; addUpdateListener { val r = Color.HSVToColor(floatArrayOf(it.animatedValue as Float, 0.9f, 1f)); bg.colors = intArrayOf(r, KeyboardThemes.blend(r, Color.BLACK, 0.2f)); bg.setStroke(dp(2), Color.WHITE) }; addListener(reset)
            }.start()
            "neon", "gold" -> {
                val c0 = if (cfg.pressAnim == "gold") Color.parseColor("#FACC15") else KeyboardThemes.getAccent(cfg.themeName)
                ValueAnimator.ofArgb(c0, bTop).apply { duration = 320L; addUpdateListener { val c = it.animatedValue as Int; bg.colors = intArrayOf(c, KeyboardThemes.blend(c, Color.BLACK, 0.25f)); bg.setStroke(dp(2), c0) }; addListener(reset) }.start()
            }
            "glitch" -> { bg.colors = intArrayOf(Color.CYAN, Color.MAGENTA); bg.setStroke(dp(2), Color.WHITE); handler.postDelayed({ bg.colors = intArrayOf(bTop, bBot); bg.setStroke(1, bStr) }, 140L) }
            else -> ValueAnimator.ofArgb(KeyboardThemes.blend(bTop, Color.WHITE, 0.32f), bTop).apply { duration = 220L; addUpdateListener { bg.colors = intArrayOf(it.animatedValue as Int, bBot) }; addListener(reset) }.start()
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
                if (cfg.autoCorrectEnabled) { val f = AutoCorrectEngine.autoCorrect(getCurrentWord(), isRussian); if (f != null) { replaceWord(f); return } }
                ic.commitText(" ", 1); updateT9Bar()
            }
            "↵" -> { ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)); ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)); updateT9Bar() }
            "⇧" -> { val now = System.currentTimeMillis(); if (isCapsLocked) { isCapsLocked = false; isCaps = false } else if (isCaps && (now - lastShiftTap) < 400L) { isCapsLocked = true; isCaps = true } else isCaps = !isCaps; lastShiftTap = now; updateLabelsOnly() }
            else -> { ic.commitText(if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key, 1); if (isCaps && !isCapsLocked) { isCaps = false; updateLabelsOnly() }; updateT9Bar() }
        }
    }

    private fun dp(v: Int): Int = KeyboardSettings.dp(this, v)
}
