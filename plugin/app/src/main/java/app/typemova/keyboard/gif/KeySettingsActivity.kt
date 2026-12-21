// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Plugin settings: BYOK entry per provider, plain-words declaration of what
 * the plugin does/needs, cache size + clear control. Keys live only in this
 * app's private prefs; the keyboard sets them through the contract too.
 *
 * Batch E accessibility/robustness: scrollable at large font sizes, dp (not
 * px) padding, a visible label per key field (hint alone disappears and is
 * not a reliable TalkBack label), password-style key fields, 48dp targets,
 * and cache walk/delete off the main thread.
 *
 * Queue 5 (audit M6): the whole window is FLAG_SECURE, so screenshots,
 * screen recording and recents thumbnails cannot capture the key fields.
 */
class KeySettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        // Queue 6 (M5): keys in encrypted storage; if it is unavailable
        // the fields stay empty and saving reports failure, never plaintext.
        val secureAvailable = GifKeyStore.prefs(this) != null
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        root.addView(TextView(this).apply {
            text = (if (secureAvailable) "" else
                "Secure storage is unavailable, so API keys cannot be read or saved. " +
                "Nothing was stored without encryption. Restart the device and try again.\n\n") +
                "TypeMova GIF Plugin\n\nThis plugin fetches GIFs and stickers from the provider " +
                "you choose (KLIPY or GIPHY) using your own free API key. Your search words go to " +
                "that provider. Nothing else is sent anywhere. The keyboard itself stays offline-capable."
            textSize = 16f
        })
        for (provider in listOf("klipy", "giphy")) {
            val label = TextView(this).apply {
                text = "$provider API key"
                textSize = 14f
                setPadding(0, dp(16), 0, dp(4))
            }
            root.addView(label)
            val field = EditText(this).apply {
                id = View.generateViewId()
                hint = "$provider API key"
                contentDescription = "$provider API key"
                inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_PASSWORD
                if (Build.VERSION.SDK_INT >= 26) {
                    setAutofillHints(View.AUTOFILL_HINT_PASSWORD)
                }
                minHeight = dp(48)
                setText(GifKeyStore.key(this@KeySettingsActivity, provider) ?: "")
            }
            label.setLabelFor(field.id)
            root.addView(field)
            root.addView(Button(this).apply {
                text = "Save $provider key"
                minHeight = dp(48)
                setOnClickListener {
                    val saved = GifKeyStore.setKey(
                        this@KeySettingsActivity, provider, field.text.toString())
                    Toast.makeText(
                        this@KeySettingsActivity,
                        if (saved) "$provider key saved"
                        else "Secure storage unavailable — key not saved",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            })
        }
        val cacheLabel = TextView(this).apply {
            text = "Cache: calculating…"
            setPadding(0, dp(16), 0, dp(4))
        }
        root.addView(cacheLabel)
        fun refreshCacheLabel() {
            Thread {
                val cacheBytes = runCatching {
                    listOf("media", "thumbs").sumOf { name ->
                        File(cacheDir, name).walkTopDown()
                            .sumOf { f -> if (f.isFile) f.length() else 0L }
                    }
                }.getOrDefault(0L)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        cacheLabel.text = "Cache: ${cacheBytes / 1024} KB (limit 50 MB)"
                    }
                }
            }.start()
        }
        refreshCacheLabel()
        root.addView(Button(this).apply {
            text = "Clear cache"
            minHeight = dp(48)
            setOnClickListener {
                Thread {
                    runCatching {
                        listOf("media", "thumbs").forEach { File(cacheDir, it).deleteRecursively() }
                    }
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            Toast.makeText(
                                this@KeySettingsActivity, "Cache cleared", Toast.LENGTH_SHORT
                            ).show()
                            refreshCacheLabel()
                        }
                    }
                }.start()
            }
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }
}
