// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

/** Shared constants for the core<->plugin contract. Keep in sync with IAiEngine.aidl. */
object AiContract {
    const val VERSION = 1
    const val PLUGIN_PACKAGE = "app.typemova.keyboard.ai"
    const val PLUGIN_ACTION = "app.typemova.keyboard.ai.ENGINE"

    const val TASK_PROOFREAD = 0
    const val TASK_TRANSLATE = 1
    const val TASK_REWRITE = 2

    const val ERR_BAD_REQUEST = 1
    const val ERR_NO_MODEL = 2
    /** Native inference engine not built into this plugin build yet. Honest, never faked. */
    const val ERR_ENGINE_NOT_BUILT = 3
    const val ERR_MODEL_TOO_LARGE = 4
    const val ERR_CANCELLED = 5
    const val ERR_DENIED = 6
    const val ERR_OTHER = 99

    /** Packages allowed to call the engine. Signature pinning is added with the release keystore. */
    val ALLOWED_CALLERS = setOf(
        "app.typemova.keyboard",
        "app.typemova.keyboard.offline",
        "app.typemova.keyboard.debug",
        "app.typemova.keyboard.offline.debug",
    )
}

class AiException(val code: Int, message: String) : Exception(message)
