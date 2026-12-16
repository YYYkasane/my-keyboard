package com.mykeyboard

import android.graphics.Color
import android.graphics.Typeface
import android.widget.Button

object KeyboardThemes {

    fun getBgColors(theme: String): IntArray = when (theme) {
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

    fun getAccent(theme: String): Int = when (theme) {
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

    fun getKeyColors(theme: String, isSpecial: Boolean): Triple<Int, Int, Int> {
        if (theme == "custom") {
            return Triple(
                if (isSpecial) Color.argb(185, 52, 52, 64) else Color.argb(160, 24, 24, 32),
                if (isSpecial) Color.argb(185, 34, 34, 44) else Color.argb(160, 14, 14, 20),
                Color.argb(105, 255, 255, 255)
            )
        }
        return when (theme) {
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

    fun applyFont(btn: Button, style: String) {
        btn.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        btn.letterSpacing = 0f
        btn.paint.textSkewX = 0f
        when (style) {
            "lux_light" -> { btn.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL); btn.letterSpacing = 0.06f }
            "titanium" -> { btn.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); btn.letterSpacing = 0.04f }
            "vogue" -> { btn.typeface = Typeface.SERIF; btn.letterSpacing = 0.05f }
            "royal" -> { btn.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); btn.setShadowLayer(6f, 0f, 2f, Color.argb(140, 212, 175, 55)) }
            "minimal" -> { btn.typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL); btn.letterSpacing = 0.08f }
            "grotesk" -> { btn.typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL); btn.letterSpacing = 0.03f }
            "prem_italic" -> { btn.typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC); btn.letterSpacing = 0.04f }
            "mono" -> btn.typeface = Typeface.MONOSPACE
            "minecraft" -> { btn.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); btn.setShadowLayer(0.5f, 5f, 5f, Color.BLACK); btn.letterSpacing = 0.08f }
            else -> btn.typeface = Typeface.DEFAULT
        }
    }

    fun blend(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        return Color.argb(
            Color.alpha(c1),
            (Color.red(c1) * inv + Color.red(c2) * ratio).toInt(),
            (Color.green(c1) * inv + Color.green(c2) * ratio).toInt(),
            (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt()
        )
    }
}
