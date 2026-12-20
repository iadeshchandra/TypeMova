// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

/**
 * The seam where llama.cpp will live (JNI). Until that native build exists,
 * the shipped implementation is [UnavailableNativeBridge], which fails
 * honestly with ERR_ENGINE_NOT_BUILT. There is deliberately no fake/stub
 * inference anywhere in this plugin: a keyboard must never present
 * invented text as an AI result.
 */
interface NativeBridge {
    val isBuilt: Boolean
    fun loadModel(path: String, threads: Int, contextTokens: Int): Boolean
    fun isModelLoaded(): Boolean
    /** Blocking generation; called on the engine's single worker thread. */
    fun generate(prompt: String, maxTokens: Int, isCancelled: () -> Boolean): String
    fun unloadModel()
}

object UnavailableNativeBridge : NativeBridge {
    override val isBuilt: Boolean = false
    override fun loadModel(path: String, threads: Int, contextTokens: Int): Boolean = false
    override fun isModelLoaded(): Boolean = false
    override fun generate(prompt: String, maxTokens: Int, isCancelled: () -> Boolean): String =
        throw AiException(AiContract.ERR_ENGINE_NOT_BUILT,
            "The offline AI engine is not built into this plugin version yet.")
    override fun unloadModel() {}
}
