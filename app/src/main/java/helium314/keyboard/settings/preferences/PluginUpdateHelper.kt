package helium314.keyboard.settings.preferences

import android.content.Context
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.updates.AppUpdatesManager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object PluginUpdateHelper {
    /**
     * H6 gate: opening a settings screen must not touch the network by
     * default. A version fetch on screen open is allowed only when the
     * user turned on the existing auto-check opt-in (Updates settings,
     * default off); otherwise the fetch waits for an explicit
     * "Check for updates" tap. Cached results from an earlier check are
     * shown without any fetch.
     */
    fun autoCheckEnabled(context: Context): Boolean =
        context.prefs().getBoolean(AppUpdatesManager.PREF_AUTO_CHECK, false)

    /** Latest version from the last check, if any. Reads prefs only, never the network. */
    fun cachedLatestVersion(context: Context, pluginId: String): String? =
        AppUpdatesManager.getPluginLatestVersion(context, pluginId)

    private val tagNameRegex = "\"tag_name\"\\s*:\\s*\"([^\"]+)\"".toRegex()

    fun isUpdateAvailable(local: String, remote: String): Boolean {
        val cleanLocal = local.removePrefix("v").trim()
        val cleanRemote = remote.removePrefix("v").trim()
        if (cleanLocal == cleanRemote) return false

        val localParts = cleanLocal.split(".").mapNotNull { it.toIntOrNull() }
        val remoteParts = cleanRemote.split(".").mapNotNull { it.toIntOrNull() }

        val maxLength = maxOf(localParts.size, remoteParts.size)
        for (i in 0 until maxLength) {
            val localPart = localParts.getOrElse(i) { 0 }
            val remotePart = remoteParts.getOrElse(i) { 0 }
            if (remotePart > localPart) return true
            if (localPart > remotePart) return false
        }
        return false
    }

    suspend fun fetchLatestReleaseTag(repoName: String): String? = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://api.github.com/repos/$repoName/releases/latest")
            val conn = url.openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "HeliboardL")
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.connect()
            try {
                if (conn.responseCode == 200) {
                    val response = conn.inputStream.bufferedReader().use { it.readText() }
                    tagNameRegex.find(response)?.groupValues?.getOrNull(1)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }
}
