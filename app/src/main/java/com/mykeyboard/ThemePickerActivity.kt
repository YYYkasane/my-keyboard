package com.mykeyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class ThemePickerActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, 1001)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                try {
                    val input = contentResolver.openInputStream(uri)
                    val original = BitmapFactory.decodeStream(input)
                    input?.close()
                    if (original != null) {
                        val maxDim = 1080
                        val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height))
                        val scaled = if (scale < 1f) {
                            Bitmap.createScaledBitmap(
                                original,
                                (original.width * scale).toInt(),
                                (original.height * scale).toInt(),
                                true
                            )
                        } else original

                        val outFile = File(filesDir, "custom_bg.jpg")
                        FileOutputStream(outFile).use { fos ->
                            scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                        }
                        getSharedPreferences("my_kb_prefs", Context.MODE_PRIVATE)
                            .edit().putString("theme", "custom").apply()
                        Toast.makeText(this, "Фон клавиатуры обновлён!", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(this, "Не удалось загрузить фото", Toast.LENGTH_SHORT).show()
                }
            }
        }
        finish()
    }
}
