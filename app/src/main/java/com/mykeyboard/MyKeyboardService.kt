package com.mykeyboard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

object KeyboardSettings {

    fun chip(ctx: Context, text: String, active: Boolean, theme: String, onClick: () -> Unit): TextView {
        val accent = KeyboardThemes.getAccent(theme)
        return TextView(ctx).apply {
            this.text = text; setTextColor(if (active && theme == "vip_gold") Color.BLACK else Color.WHITE)
            typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 12).toFloat()
                if (active) { setColor(accent); setStroke(dp(ctx, 1), Color.WHITE) } else { setColor(Color.parseColor("#222230")); setStroke(dp(ctx, 1), Color.parseColor("#38384D")) }
            }
            setPadding(dp(ctx, 13), dp(ctx, 7), dp(ctx, 13), dp(ctx, 7))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, dp(ctx, 6), 0) }
            setOnClickListener { onClick() }
        }
    }

    fun actionBtn(ctx: Context, text: String, bgColor: Int, strokeColor: Int, onClick: () -> Unit): Button = Button(ctx).apply {
        this.text = text; isAllCaps = false; stateListAnimator = null; typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (bgColor == Color.parseColor("#E5C158")) Color.BLACK else Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        background = GradientDrawable().apply { cornerRadius = dp(ctx, 14).toFloat(); setColor(bgColor); setStroke(dp(ctx, 1), strokeColor) }
        setOnClickListener { onClick() }
    }

    private fun card(ctx: Context, title: String, options: List<Pair<String, String>>, current: String, theme: String, onSelect: (String) -> Unit): LinearLayout {
        val c = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#1A1A26"), Color.parseColor("#111119"))).apply { cornerRadius = dp(ctx, 16).toFloat(); setStroke(dp(ctx, 1), Color.parseColor("#2E2E40")) }
            setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, dp(ctx, 8)) }
        }
        c.addView(TextView(ctx).apply { text = title; setTextColor(Color.parseColor("#F4F4F5")); typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f); setPadding(dp(ctx, 2), 0, 0, dp(ctx, 7)) })
        val scroll = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false }
        val items = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for ((name, value) in options) items.addView(chip(ctx, name, current == value, theme) { onSelect(value) })
        scroll.addView(items); c.addView(scroll)
        return c
    }

    fun render(
        ctx: Context, container: LinearLayout, theme: String, font: String, waveOn: Boolean,
        pressAnim: String, wavePal: String, bgEff: String, autoCorr: Boolean, vibro: String, sound: String,
        onPick: (String, String) -> Unit, onGallery: () -> Unit, onPaint: () -> Unit, onResetColors: () -> Unit, onClose: () -> Unit
    ) {
        container.removeAllViews()
        val accent = KeyboardThemes.getAccent(theme)
        container.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#13131D"), Color.parseColor("#08080C")))

        val header = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(ctx, 4), dp(ctx, 2), dp(ctx, 4), dp(ctx, 10)) }
        header.addView(TextView(ctx).apply {
            text = "✦ VIP STUDIO"; setTextColor(accent); typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.14f; setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(chip(ctx, "✕", false, theme, onClose))
        container.addView(header)

        val scroll = ScrollView(ctx).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 335)) }
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        list.addView(card(ctx, "🎨 Темы", listOf("VIP Золото" to "vip_gold", "Рубин" to "ruby", "Сапфир" to "sapphire", "Аметист" to "amethyst", "Изумруд" to "emerald", "Киберпанк" to "cyber", "Закат" to "sunset", "Карбон" to "carbon", "Арктика" to "arctic", "Обсидиан" to "vip_dark", "Своё фото" to "custom"), theme, theme) { if (it == "custom") onGallery() else onPick("theme", it) })
        list.addView(actionBtn(ctx, "🖼 Фото из галереи", Color.parseColor("#181824"), accent, onGallery).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 42)).apply { setMargins(0, 0, 0, dp(ctx, 8)) } })
        list.addView(card(ctx, "✍️ Шрифты (RU + EN)", listOf("Люкс Light" to "lux_light", "Титаниум" to "titanium", "Vogue Serif" to "vogue", "Королевский" to "royal", "Минимал" to "minimal", "Нео-Гротеск" to "grotesk", "Italic" to "prem_italic", "Mono" to "mono", "Minecraft" to "minecraft", "Обычный" to "default"), font, theme) { onPick("fontStyle", it) })
        list.addView(card(ctx, "🌊 Волна Samsung", listOf("Вкл" to "on", "Выкл" to "off"), if (waveOn) "on" else "off", theme) { onPick("waveEnabled", it) })
        list.addView(card(ctx, "⚡ Эффект клавиш", listOf("Радужный" to "rainbow", "Неон" to "neon", "Золото" to "gold", "Глитч" to "glitch", "Желе" to "jelly", "Переворот" to "flip", "Дрожь" to "shake", "Хлопок" to "pop", "Плавный" to "smooth", "Пружина" to "bounce", "Выкл" to "none"), pressAnim, theme) { onPick("pressAnim", it) })
        list.addView(card(ctx
