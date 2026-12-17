package com.mykeyboard

import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MyKeyboardService : InputMethodService() {

    private fun ping(text: String) {
        try { Toast.makeText(this, text, Toast.LENGTH_SHORT).show() } catch (_: Throwable) {}
    }

    override fun onCreate() {
        super.onCreate()
        ping("MyKeyboard: onCreate")
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        ping("MyKeyboard: onCreateInputView")
        val h = (220 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#16A34A"))
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)
            minimumHeight = h
        }
        box.addView(TextView(this).apply {
            text = "ТЕСТ v2 РАБОТАЕТ"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
        })
        box.addView(Button(this).apply {
            text = "Напечатать ОК"
            setOnClickListener { currentInputConnection?.commitText("ОК ", 1) }
        })
        return box
    }
}
