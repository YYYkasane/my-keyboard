package com.mykeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var statusText: TextView

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111119"))
            setPadding(dp(20), dp(40), dp(20), dp(24))
        }

        root.addView(TextView(this).apply {
            text = "MyKeyboard — Диагностика"
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(0, 0, 0, dp(16))
        })

        statusText = TextView(this).apply {
            setTextColor(Color.parseColor("#E5E7EB"))
            textSize = 14f
            setBackgroundColor(Color.parseColor("#1E1E2C"))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setTextIsSelectable(true)
        }
        root.addView(statusText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(16) })

        root.addView(Button(this).apply {
            text = "1. Открыть настройки клавиатур"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        root.addView(Button(this).apply {
            text = "2. Выбрать клавиатуру"
            setOnClickListener {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(16) })

        val testInput = EditText(this).apply {
            hint = "Нажми сюда для проверки ввода..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#9CA3AF"))
            setBackgroundColor(Color.parseColor("#222230"))
            setPadding(dp(12), dp(14), dp(12), dp(14))
            gravity = Gravity.TOP or Gravity.START
        }
        root.addView(testInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(90)
        ))

        root.addView(Button(this).apply {
            text = "Обновить статус"
            setOnClickListener { refreshStatus() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111119"))
            addView(root)
        })
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val registered = imm.inputMethodList.find { it.packageName == packageName }
        val enabled = imm.enabledInputMethodList.find { it.packageName == packageName }
        val defaultIme = try {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) ?: "не задана"
        } catch (t: Throwable) {
            "ошибка: ${t.message}"
        }

        statusText.text = buildString {
            appendLine("Пакет: $packageName")
            appendLine("В системе: ${if (registered != null) "ДА (${registered.id})" else "НЕТ"}")
            appendLine("Включена тумблером: ${if (enabled != null) "ДА" else "НЕТ"}")
            appendLine("Языки (subtypes): ${registered?.subtypeCount ?: 0}")
            appendLine("Текущая по умолчанию:\n$defaultIme")
        }
    }
}
