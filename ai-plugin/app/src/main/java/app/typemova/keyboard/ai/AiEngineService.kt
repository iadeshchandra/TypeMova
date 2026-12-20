// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import java.util.concurrent.Executors

/**
 * Bound service the keyboard talks to (explicit package + action, like the
 * GIF plugin). Callers are restricted to the TypeMova keyboard packages;
 * signature pinning joins when the release keystore exists (owner-hand),
 * mirroring the GIF plugin's seam.
 */
class AiEngineService : Service() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var store: ModelStore
    private lateinit var core: EngineCore

    override fun onCreate() {
        super.onCreate()
        store = ModelStore(this)
        core = EngineCore(UnavailableNativeBridge) { store.modelPath() }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun callerAllowed(): Boolean {
        val uid = Binder.getCallingUid()
        if (uid == android.os.Process.myUid()) return true
        val pkgs = packageManager.getPackagesForUid(uid) ?: return false
        return pkgs.any { it in AiContract.ALLOWED_CALLERS }
    }

    private val binder = object : IAiEngine.Stub() {
        override fun getContractVersion(): Int = AiContract.VERSION
        override fun isReady(): Boolean = callerAllowed() && core.isReady()
        override fun getModelName(): String? = if (callerAllowed()) store.modelName() else null

        override fun generate(requestId: Int, task: Int, text: String?, instruction: String?,
                              sourceLang: String?, targetLang: String?, cb: IAiCallback?) {
            if (!callerAllowed()) {
                cb?.onError(requestId, AiContract.ERR_DENIED, "Caller not allowed"); return
            }
            executor.execute {
                try {
                    val out = core.generate(requestId, task, text.orEmpty(), instruction, sourceLang, targetLang)
                    cb?.onResult(requestId, out)
                } catch (e: AiException) {
                    cb?.onError(requestId, e.code, e.message)
                } catch (e: Exception) {
                    cb?.onError(requestId, AiContract.ERR_OTHER, e.message ?: "Unknown error")
                }
            }
        }

        override fun cancel(requestId: Int) { if (callerAllowed()) core.cancel(requestId) }
        override fun unloadModel(): Boolean {
            if (!callerAllowed()) return false
            core.unload(); return true
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder
}
