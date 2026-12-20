// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.concurrent.thread

/**
 * The plugin's only screen: import / replace / delete the GGUF model.
 * Plain views, no Compose — this app stays tiny. Copy is honest about the
 * engine state: until the native llama.cpp bridge is built in, importing a
 * model stores it safely but generation reports ERR_ENGINE_NOT_BUILT.
 */
class ModelPickerActivity : Activity() {
    private lateinit var store: ModelStore
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ModelStore(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        root.addView(TextView(this).apply {
            text = "TypeMova AI Plugin"; textSize = 22f
        })
        status = TextView(this).apply { textSize = 16f; setPadding(0, 32, 0, 32) }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Choose a GGUF model file"
            setOnClickListener {
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }, REQ_PICK)
            }
        })
        root.addView(Button(this).apply {
            text = "Delete imported model"
            setOnClickListener { store.deleteModel(); refresh("Model deleted.") }
        })
        setContentView(root)
        refresh(null)
    }

    @Deprecated("startActivityForResult is fine for this single-picker screen")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri: Uri = data?.data ?: return
        if (requestCode != REQ_PICK || resultCode != RESULT_OK) return
        status.text = "Importing…"
        thread {
            val result = store.importFrom(uri)
            runOnUiThread {
                refresh(when (result) {
                    is ModelStore.ImportResult.Ok ->
                        "Imported ${result.name} (${result.bytes / (1024 * 1024)} MB)." +
                            if (result.warnLarge) " It is large for this phone and may run slowly." else ""
                    is ModelStore.ImportResult.Failed -> result.message
                })
            }
        }
    }

    private fun refresh(message: String?) {
        val name = store.modelName()
        status.text = listOfNotNull(
            message,
            if (name == null) "No model imported yet."
            else "Model: $name (${store.modelBytes() / (1024 * 1024)} MB)",
            "This plugin has no internet permission. Your model and text never leave the phone.",
            "Note: the inference engine is not built into this version yet; " +
                "the keyboard will say so instead of inventing results.",
        ).joinToString("\n\n")
    }

    private companion object { const val REQ_PICK = 1 }
}
