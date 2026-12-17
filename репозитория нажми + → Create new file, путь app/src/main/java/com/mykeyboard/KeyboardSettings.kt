package com.mykeyboard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

data class KbConfig(
    var pressAnim: String = "rainbow",
    var waveEnabled: Boolean = true,
    var wavePalette: String = "cyan_green",
    var bgEffect: String = "none",
    var fontStyle: String = "lux_light",
    var vibroMode: String = "medium",
    var soundMode: String = "standard",
    var themeName: String = "vip_gold",
    var autoCorrectEnabled: Boolean = true
)

object KeyboardSettings {

    private const val PREFS = "my_kb_prefs"

    fun load(context: Context): KbConfig = try {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        KbConfig(
            pressAnim = p.getString("pressAnim", "rainbow") ?: "rainbow",
            waveEnabled = (p.getString("waveEnabled", "on") ?: "on") == "on",
            wavePalette = p.getString("wavePalette", "cyan_green") ?: "cyan_green",
            bgEffect = p.getString("bgEffect", "none") ?: "none",
            fontStyle = p.getString("fontStyle", "lux_light") ?: "lux_light",
            vibroMode = p.getString("vibroMode", "medium") ?: "medium",
            soundMode = p.getString("soundMode", "standard") ?: "standard",
            themeName = p.getString("theme", "vip_gold") ?: "vip_gold",
            autoCorrectEnabled = (p.getString("autoCorrect", "on") ?: "on") == "on"
        )
    } catch (_: Throwable) {
        KbConfig()
    }

    fun save(context: Context, key: String, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, value).apply()
    }

    fun saveKeyColor(context: Context, keyId: String, color: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("key_int_$keyId", color).apply()
    }

    fun getKeyColor(context: Context, keyId: String): Int? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let {
            if (it.contains("key_int_$keyId")) it.getInt("key_int_$keyId", 0) else null
        }

    fun clearAllKeyColors(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val e = p.edit()
        for (k in p.all.keys) if (k.startsWith("key_int_")) e.remove(k)
        e.apply()
    }

    fun resetAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    fun createChip(context: Context, themeName: String, text: String, active: Boolean, onClick: () -> Unit): TextView {
        val accent = KeyboardThemes.getAccent(themeName)
        return TextView(context).apply {
            this.text = text
            setTextColor(if (active && themeName == "vip_gold") Color.BLACK else Color.WHITE)
            typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 12).toFloat()
                if (active) {
                    setColor(accent)
                    setStroke(dp(context, 1), Color.WHITE)
                } else {
                    setColor(Color.parseColor("#222230"))
                    setStroke(dp(context, 1), Color.parseColor("#38384D"))
                }
            }
            setPadding(dp(context, 13), dp(context, 7), dp(context, 13), dp(context, 7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, dp(context, 6), 0) }
            setOnClickListener { onClick() }
        }
    }

    fun createActionButton(
        context: Context,
        text: String,
        bgColor: Int,
        strokeColor: Int,
        onClick: () -> Unit
    ): Button = Button(context).apply {
        this.text = text
        isAllCaps = false
        stateListAnimator = null
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (bgColor == Color.parseColor("#E5C158")) Color.BLACK else Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 14).toFloat()
            setColor(bgColor)
            setStroke(dp(context, 1), strokeColor)
        }
        setOnClickListener { onClick() }
    }

    private fun createCard(
        context: Context,
        themeName: String,
        title: String,
        options: List<Pair<String, String>>,
        current: String,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#1A1A26"), Color.parseColor("#111119"))
            ).apply {
                cornerRadius = dp(context, 16).toFloat()
                setStroke(dp(context, 1), Color.parseColor("#2E2E40"))
            }
            setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(context, 8)) }
        }
        card.addView(TextView(context).apply {
            text = title
            setTextColor(Color.parseColor("#F4F4F5"))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(context, 2), 0, 0, dp(context, 7))
        })
        val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        val items = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for ((name, value) in options) {
            items.addView(createChip(context, themeName, name, current == value) { onSelect(value) })
        }
        scroll.addView(items)
        card.addView(scroll)
        return card
    }

    fun renderSettings(
        context: Context,
        container: LinearLayout,
        cfg: KbConfig,
        onUpdate: (kind: String) -> Unit
    ) {
        container.removeAllViews()
        val accent = KeyboardThemes.getAccent(cfg.themeName)
        container.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#13131D"), Color.parseColor("#08080C"))
        )

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(context, 4), dp(context, 2), dp(context, 4), dp(context, 10))
        }
        header.addView(TextView(context).apply {
            text = "✦ VIP STUDIO"
            setTextColor(accent)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.14f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(createChip(context, cfg.themeName, "✕", false) { onUpdate("close") })
        container.addView(header)

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 335))
        }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        fun addCard(title: String, options: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
            list.addView(createCard(context, cfg.themeName, title, options, current, onPick))
        }

        addCard("🎨 Темы оформления", listOf(
            "VIP Золото" to "vip_gold", "Рубин" to "ruby", "Сапфир" to "sapphire",
            "Аметист" to "amethyst", "Изумруд" to "emerald", "Киберпанк" to "cyber",
            "Закат" to "sunset", "Карбон" to "carbon", "Арктика" to "arctic",
            "Обсидиан" to "vip_dark", "Своё фото" to "custom"
        ), cfg.themeName) {
            if (it == "custom") onUpdate("gallery") else {
                cfg.themeName = it; save(context, "theme", it)
                onUpdate("theme"); renderSettings(context, container, cfg, onUpdate)
            }
        }

        list.addView(createActionButton(context, "🖼 Загрузить фото из галереи", Color.parseColor("#181824"), accent) {
            onUpdate("gallery")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 44)).apply {
                setMargins(0, dp(2), 0, dp(8))
            }
        })

        addCard("✍️ Дорогие шрифты (RU + EN)", listOf(
            "Люкс Light" to "lux_light", "Титаниум" to "titanium", "Vogue Serif" to "vogue",
            "Королевский" to "royal", "Минимал" to "minimal", "Нео-Гротеск" to "grotesk",
            "Премиум Italic" to "prem_italic", "Кибер Mono" to "mono", "Minecraft" to "minecraft", "Обычный" to "default"
        ), cfg.fontStyle) {
            cfg.fontStyle = it; save(context, "fontStyle", it)
            onUpdate("keys"); renderSettings(context, container, cfg, onUpdate)
        }

        addCard("🌊 Волна Samsung (поверх эффектов)", listOf("Включена" to "on", "Выключена" to "off"),
            if (cfg.waveEnabled) "on" else "off"
        ) {
            cfg.waveEnabled = (it == "on"); save(context, "waveEnabled", it)
            onUpdate("none"); renderSettings(context, container, cfg, onUpdate)
        }

        addCard("⚡ Эффект нажатия клавиш", listOf(
            "Радужный" to "rainbow", "Неон" to "neon", "Золото" to "gold", "Глитч" to "glitch",
            "Желе" to "jelly", "Переворот" to "flip", "Дрожь" to "shake", "Хлопок" to "pop",
            "Плавный" to "smooth", "Пружина" to "bounce", "Выкл" to "none"
        ), cfg.pressAnim) {
            cfg.pressAnim = it; save(context, "pressAnim", it)
            onUpdate("none"); renderSettings(context, container, cfg, onUpdate)
        }

        addCard("🌈 Цвет волны и линии свайпа", listOf(
            "Голубо-зелёный" to "cyan_green", "Неон-розовый" to "pink_purple",
            "Золото" to "gold_orange", "Океан" to "ocean", "Закат" to "sunset",
            "Радуга" to "rainbow", "Белый" to "white"
        ), cfg.wavePalette) {
            cfg.wavePalette = it; save(context, "wavePalette", it)
            onUpdate("wave_palette"); renderSettings(context, container, cfg, onUpdate)
        }

        addCard("✨ Анимации фона", listOf(
            "Снег" to "snow", "Матрица" to "matrix", "Дождь" to "rain", "Сакура" to "sakura",
            "Аврора" to "aurora", "Кибер" to "cyber", "Звёзды" to "stars", "Искры" to "fire", "Выкл" to "none"
        ), cfg.bgEffect) {
            cfg.bgEffect = it; save(context, "bgEffect", it)
            onUpdate("bg_effect"); renderSettings(context, container, cfg, onUpdate)
        }

        addCard("🧠 Т9 и Автоисправление", listOf("Включено" to "on", "Выключено" to "off"),
            if (cfg.autoCorrectEnabled) "on" else "off"
        ) {
            cfg.autoCorrectEnabled = (it == "on"); save(context, "autoCorrect", it)
            onUpdate("t9"); renderSettings(context, container, cfg, onUpdate)
        }

        addCard("📳 Вибрация", listOf("Выкл" to "off", "Слабая" to "light", "Средняя" to "medium", "Сильная" to "strong"),
            cfg.vibroMode
        ) {
            cfg.vibroMode = it; save(context, "vibroMode", it)
            onUpdate("feedback"); renderSettings(context, container, cfg, onUpdate)
        }

        addCard("🔊 Звук", listOf("Выкл" to "off", "Стандарт" to "standard", "Клик" to "click", "Мягкий" to "soft"),
            cfg.soundMode
        ) {
            cfg.soundMode = it; save(context, "soundMode", it)
            onUpdate("feedback"); renderSettings(context, container, cfg, onUpdate)
        }

        val colorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 4), 0, dp(context, 6))
        }
        colorRow.addView(createActionButton(context, "🎨 Красить кнопки", Color.parseColor("#181824"), accent) {
            onUpdate("color")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 44), 1.4f).apply { setMargins(0, 0, dp(context, 4), 0) }
        })
        colorRow.addView(createActionButton(context, "Сбросить цвета", Color.parseColor("#14141C"), Color.parseColor("#3F3F46")) {
            clearAllKeyColors(context)
            onUpdate("keys")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 44), 1f).apply { setMargins(dp(context, 4), 0, 0, 0) }
        })
        list.addView(colorRow)

        list.addView(createActionButton(context, "↺ Сбросить все настройки", Color.parseColor("#2A0F14"), Color.parseColor("#EF4444")) {
            resetAll(context)
            onUpdate("reset_all")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 42)).apply {
                setMargins(0, dp(context, 2), 0, dp(context, 6))
            }
        })

        scroll.addView(list)
        container.addView(scroll)
        container.addView(createActionButton(context, "Готово", accent, Color.WHITE) {
            onUpdate("close")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 46)).apply {
                setMargins(0, dp(context, 8), 0, 0)
            }
        })
    }

    fun renderColorPicker(
        context: Context,
        container: LinearLayout,
        initialColor: Int,
        onColorPicked: (Int) -> Unit,
        onBack: () -> Unit,
        onStartPaint: () -> Unit
    ) {
        container.removeAllViews()
        val wheel = ColorWheelView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 250))
            setInitialColor(initialColor)
        }
        val slider = BrightnessSliderView(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 38)).apply {
                setMargins(dp(context, 16), dp(context, 4), dp(context, 16), dp(context, 12))
            }
        }
        wheel.onColorChanged = { color, pure ->
            onColorPicked(color)
            slider.setBaseColor(pure)
        }
        slider.onBrightnessChanged = { wheel.setBrightness(it) }
        val btnRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(createActionButton(context, "Назад", Color.parseColor("#18181B"), Color.parseColor("#3F3F46"), onBack).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 46), 1f).apply { setMargins(0, 0, dp(context, 4), 0) }
        })
        btnRow.addView(createActionButton(context, "Красить клавиши", Color.parseColor("#16A34A"), Color.parseColor("#4ADE80"), onStartPaint).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(context, 46), 1.6f).apply { setMargins(dp(context, 4), 0, 0, 0) }
        })
        container.addView(wheel)
        container.addView(slider)
        container.addView(btnRow)
    }
}
