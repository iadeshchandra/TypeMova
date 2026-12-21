// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.voice

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import com.leanbitlab.leantype.voice.ModelImportRequest
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Log
import helium314.keyboard.latin.utils.NetworkUtils
import helium314.keyboard.latin.utils.prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

object VoiceDownloadDispatcher {
    private const val TAG = "VoiceDownloadDispatcher"

    // Observable download state for Compose UI
    val downloadingModelId = mutableStateOf<String?>(null)
    val downloadProgress = mutableFloatStateOf(0f)

    fun hasInternetPermission(context: Context): Boolean {
        return context.packageManager.checkPermission(
            "android.permission.INTERNET",
            context.packageName
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun downloadAndInstall(
        context: Context,
        model: VoiceModelItem,
        pluginManager: VoicePluginManager,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (!pluginManager.isPluginInstalled()) {
            withContext(Dispatchers.Main) {
                onError(context.getString(R.string.voice_plugin_not_installed))
            }
            return@withContext
        }

        if (!hasInternetPermission(context)) {
            withContext(Dispatchers.Main) {
                fallbackToBrowser(context, model)
            }
            return@withContext
        }

        if (!NetworkUtils.isNetworkAvailable(context)) {
            withContext(Dispatchers.Main) {
                onError(context.getString(R.string.voice_no_internet_warning))
            }
            return@withContext
        }

        withContext(Dispatchers.Main) {
            downloadingModelId.value = model.id
            downloadProgress.floatValue = 0f
        }

        val cacheDir = File(context.cacheDir, "models")
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val tempFile = File(cacheDir, "download_${model.id}.bin")
        if (tempFile.exists()) tempFile.delete()

        try {
            Log.i(TAG, "Starting in-app download for ${model.displayName}")
            // Queue 6 (M11): https-only, every redirect hop validated before
            // following, timeouts, 512 MiB cap (largest listed model is
            // 182 MB). The registry carries no sha256 for voice models, so
            // integrity rests on https + cap; sha256 stays null to the
            // plugin rather than inventing a hash we do not have.
            helium314.keyboard.latin.utils.HardenedHttp.downloadToFile(
                model.downloadUrl, tempFile,
                helium314.keyboard.latin.utils.DownloadPolicy.MAX_VOICE_MODEL_BYTES,
                "LeanType-Android",
                connectTimeoutMs = 15_000, readTimeoutMs = 60_000
            ) { progress ->
                ensureActive()
                downloadProgress.floatValue = progress
            }

            Log.i(TAG, "Download complete (${tempFile.length()} bytes). Dispatching import to voice plugin...")

            val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val imported = try {
                val request = ModelImportRequest(
                    engineType = model.engineType,
                    language = model.language,
                    sha256 = null,
                    sizeBytes = tempFile.length(),
                    file = pfd
                )
                withTimeoutOrNull(15000L) {
                    pluginManager.bindAndImport(request)
                } ?: false
            } finally {
                try { pfd.close() } catch (_: Exception) {}
                try { tempFile.delete() } catch (_: Exception) {}
            }

            withContext(Dispatchers.Main) {
                downloadingModelId.value = null
                downloadProgress.floatValue = 0f
                if (imported) {
                    context.prefs().edit().putString("installed_model_${model.engineType}", model.id).apply()
                    Toast.makeText(context, context.getString(R.string.voice_model_installed_success, model.displayName), Toast.LENGTH_SHORT).show()
                    onSuccess()
                } else {
                    val msg = if (!pluginManager.isPluginInstalled()) {
                        context.getString(R.string.voice_plugin_not_installed)
                    } else {
                        context.getString(R.string.voice_plugin_import_failed)
                    }
                    onError(msg)
                }
            }
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Model download failed", e)
            try { tempFile.delete() } catch (_: Exception) {}
            withContext(Dispatchers.Main) {
                downloadingModelId.value = null
                downloadProgress.floatValue = 0f
                onError(e.localizedMessage ?: context.getString(R.string.download_failed))
            }
        } finally {
            // a cancelled download would otherwise keep all download buttons disabled
            downloadingModelId.value = null
            downloadProgress.floatValue = 0f
        }
    }

    fun fallbackToBrowser(context: Context, model: VoiceModelItem) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(model.browserUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Toast.makeText(context, context.getString(R.string.voice_opening_browser_for, model.displayName), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch browser", e)
        }
    }
}
