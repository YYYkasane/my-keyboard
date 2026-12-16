package com.mykeyboard

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout

class MyKeyboardService : InputMethodService() {

    private var isRussian = true
    private var isCaps = false
    private var isSymbols = false
    private lateinit var rootLayout: LinearLayout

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

    override fun onCreateInputView(): View {
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#18181B"))
            setPadding(dp(4), dp(8), dp(4), dp(12))
        }
        renderKeys()
        return rootLayout
    }

    private fun renderKeys() {
        rootLayout.removeAllViews()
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
                    dp(48)
                ).apply { setMargins(0, dp(3), 0, dp(3)) }
            }
            for (key in row) {
                val label = if (isCaps && !isSymbols && key.length == 1) key.uppercase() else key
                val isSpecial = key == "⇧" || key == "⌫"
                val weight = if (isSpecial) 1.4f else 1f
                rowLayout.addView(createKeyButton(label, weight, isSpecial) {
                    handleKey(key)
                })
            }
            rootLayout.addView(rowLayout)
        }

        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply { setMargins(0, dp(3), 0, dp(3)) }
        }

        bottomRow.addView(createKeyButton(if (isSymbols) "АБВ" else "123", 1.5f, true) {
            isSymbols = !isSymbols
            renderKeys()
        })
        bottomRow.addView(createKeyButton(if (isRussian) "RU" else "EN", 1.3f, true) {
            isSymbols = false
            isRussian = !isRussian
            renderKeys()
        })
        bottomRow.addView(createKeyButton(" ", 4.5f, false) {
            currentInputConnection?.commitText(" ", 1)
        })
        bottomRow.addView(createKeyButton(".", 1f, false) {
            currentInputConnection?.commitText(".", 1)
        })
        bottomRow.addView(createKeyButton("↵", 1.7f, true) {
            currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        })

        rootLayout.addView(bottomRow)
    }

    private fun handleKey(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "⌫" -> ic.deleteSurroundingText(1, 0)
            "⇧" -> {
                isCaps = !isCaps
                renderKeys()
            }
            else -> {
                val text = if (isCaps && !isSymbols) key.uppercase() else key
                ic.commitText(text, 1)
                if (isCaps) {
                    isCaps = false
                    renderKeys()
                }
            }
        }
    }

    private fun createKeyButton(
        text: String,
        weight: Float,
        isSpecial: Boolean,
        onClick: () -> Unit
    ): Button {
        val bg = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor(if (isSpecial) "#3F3F46" else "#27272A"))
        }
        return Button(this).apply {
            this.text = text
            isAllCaps = false
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            gravity = Gravity.CENTER
            background = bg
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                weight
            ).apply { setMargins(dp(2), 0, dp(2), 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }
}
