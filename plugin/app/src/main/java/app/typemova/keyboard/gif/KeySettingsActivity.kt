// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Plugin settings: BYOK entry per provider, plain-words declaration of what
 * the plugin does/needs, cache size + clear control. Keys live only in this
 * app's private prefs; the keyboard sets them through the contract too.
 */
class KeySettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("gif_plugin", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        root.addView(TextView(this).apply {
            text = "TypeMova GIF Plugin\n\nThis plugin fetches GIFs and stickers from the provider " +
                "you choose (KLIPY or GIPHY) using your own free API key. Your search words go to " +
                "that provider. Nothing else is sent anywhere. The keyboard itself stays offline-capable."
            textSize = 16f
        })
        for (provider in listOf("klipy", "giphy")) {
            val field = EditText(this).apply {
                hint = "$provider API key"
                setText(prefs.getString("key_$provider", ""))
            }
            root.addView(field)
            root.addView(Button(this).apply {
                text = "Save $provider key"
                setOnClickListener {
                    prefs.edit().putString("key_$provider", field.text.toString().trim()).apply()
                    Toast.makeText(this@KeySettingsActivity, "$provider key saved", Toast.LENGTH_SHORT).show()
                }
            })
        }
        val cacheBytes = listOf("media", "thumbs").sumOf { File(cacheDir, it).walkTopDown().sumOf { f -> f.length() } }
        root.addView(TextView(this).apply { text = "Cache: ${cacheBytes / 1024} KB (limit 50 MB)" })
        root.addView(Button(this).apply {
            text = "Clear cache"
            setOnClickListener {
                listOf("media", "thumbs").forEach { File(cacheDir, it).deleteRecursively() }
                Toast.makeText(this@KeySettingsActivity, "Cache cleared", Toast.LENGTH_SHORT).show()
            }
        })
        setContentView(root)
    }
}
