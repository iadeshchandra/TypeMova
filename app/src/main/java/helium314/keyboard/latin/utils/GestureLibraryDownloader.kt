// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Helper class to download the gesture typing library from a trusted source.
 * The library is downloaded from the openboard repository which is referenced
 * in the official HeliBoard README.
 */
object GestureLibraryDownloader {
    private const val TAG = "GestureLibraryDownloader"
    private const val USER_AGENT = "LeanType/1.0"
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 60_000
    
    // Base URL for the gesture library files from the trusted openboard repository
    // This is the official source referenced in HeliBoard's README
    private const val BASE_URL = "https://raw.githubusercontent.com/erkserkserks/openboard/46fdf2b550035ca69299ce312fa158e7ade36967/app/src/main/jniLibs"
    private const val LIB_NAME = "libjni_latinimegoogle.so"
    
    /**
     * Returns the download URL for the device's primary architecture.
     */
    fun getDownloadUrl(): String? {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: return null
        return "$BASE_URL/$abi/$LIB_NAME"
    }
    
    /**
     * Returns the device's primary ABI (architecture).
     */
    fun getDeviceAbi(): String = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
    
    /**
     * Downloads the gesture library (or the file at [source]) to the app's files directory.
     * 
     * @param context Application context
     * @param onProgress Callback for download progress (0-100)
     * @return The downloaded file, or null if download failed
     */
    suspend fun downloadLibrary(
        context: Context,
        source: String? = getDownloadUrl(),
        onProgress: ((Int) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = source ?: return@withContext Result.failure(Exception("Unsupported device architecture"))
        
        try {
            // Queue 6 (M11): https + per-hop validation + timeouts + cap.
            // URL is pinned to a commit; no manifest hash exists for the .so.
            val tempFile = File(context.filesDir, "tmplib_download")
            HardenedHttp.downloadToFile(
                downloadUrl, tempFile, DownloadPolicy.MAX_GESTURE_LIB_BYTES, USER_AGENT,
                connectTimeoutMs = CONNECT_TIMEOUT_MS, readTimeoutMs = READ_TIMEOUT_MS
            ) { progress -> onProgress?.invoke((progress * 100).toInt()) }
            Log.i(TAG, "Download complete: ${tempFile.length()} bytes")
            Result.success(tempFile)
                } catch (e: Exception) {
            Log.e(TAG, "Download failed", e)
            Result.failure(e)
        }
    }
    
    /**
     * Checks if the gesture library is available for download (device architecture supported).
     */
    fun isDownloadAvailable(): Boolean {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: return false
        // Only these architectures have libraries available
        return abi in listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
    }
}
