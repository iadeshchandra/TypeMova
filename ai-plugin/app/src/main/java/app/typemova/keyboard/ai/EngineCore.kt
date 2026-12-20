// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

import java.util.concurrent.ConcurrentHashMap

/**
 * Request handling above the native bridge (pure JVM apart from the bridge,
 * unit-tested with a test fake). One generation at a time is enforced by the
 * service's single-thread executor; cancellation is cooperative.
 */
class EngineCore(
    private val bridge: NativeBridge,
    private val modelPath: () -> String?,
) {
    private val cancelled = ConcurrentHashMap.newKeySet<Int>()

    fun isReady(): Boolean = bridge.isBuilt && modelPath() != null

    fun cancel(requestId: Int) { cancelled.add(requestId) }

    fun generate(requestId: Int, task: Int, text: String, instruction: String?,
                 sourceLang: String?, targetLang: String?): String {
        if (text.isBlank()) throw AiException(AiContract.ERR_BAD_REQUEST, "No text")
        if (!bridge.isBuilt) throw AiException(AiContract.ERR_ENGINE_NOT_BUILT,
            "The offline AI engine is not built into this plugin version yet.")
        val path = modelPath()
            ?: throw AiException(AiContract.ERR_NO_MODEL,
                "No model imported. Open the TypeMova AI Plugin and choose a GGUF model file.")
        if (!bridge.isModelLoaded() && !bridge.loadModel(path, threads = 4, contextTokens = 2048))
            throw AiException(AiContract.ERR_OTHER, "The model could not be loaded.")
        val prompt = PromptBuilder.build(task, text, instruction, sourceLang, targetLang)
        try {
            val out = bridge.generate(prompt, maxTokens = 512) { requestId in cancelled }
            if (requestId in cancelled)
                throw AiException(AiContract.ERR_CANCELLED, "Cancelled")
            return out.trim().ifEmpty {
                throw AiException(AiContract.ERR_OTHER, "The model returned no text.")
            }
        } finally {
            cancelled.remove(requestId)
        }
    }

    fun unload() = bridge.unloadModel()
}
