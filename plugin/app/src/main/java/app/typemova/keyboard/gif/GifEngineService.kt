// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Binder
import android.os.IBinder
import android.os.Process
import android.os.ParcelFileDescriptor
import com.leanbitlab.leantype.gif.Contract
import com.leanbitlab.leantype.gif.GifException
import com.leanbitlab.leantype.gif.GifItem
import com.leanbitlab.leantype.gif.IGifCallback
import com.leanbitlab.leantype.gif.IGifEngine
import com.leanbitlab.leantype.gif.ProviderInfo
import java.io.File
import java.util.concurrent.Executors

/**
 * TypeMova GIF plugin engine service. Implements the existing AIDL contract so
 * the core panel works unchanged once package/cert pinning points here.
 * Skeleton honesty: structure complete; live provider calls unverified without
 * a user key; thumbnail provider + cache files are minimal-but-real.
 */
class GifEngineService : Service() {
    private val io = Executors.newFixedThreadPool(3) { r -> Thread(r, "gif-plugin").apply { isDaemon = true } }
    private val prefs by lazy { getSharedPreferences("gif_plugin", Context.MODE_PRIVATE) }
    private val cachePolicy = CachePolicy()

    private fun key(provider: String): String? =
        prefs.getString("key_$provider", null)?.takeIf { it.isNotBlank() }

    /**
     * The service is exported so the keyboard (a different app) can bind.
     * Without a caller check any installed app could bind and read the
     * user's BYOK API key back through getCredential. Only a caller signed
     * with the same certificate as this plugin (the TypeMova keyboard) is
     * served. Device-test note: debug keyboard + debug plugin must share a
     * signing key, otherwise GIF fails loudly with ERR_DENIED, never silently.
     */
    private fun callerAllowed(): Boolean {
        val callingUid = Binder.getCallingUid()
        if (callingUid == Process.myUid()) return true
        return try {
            packageManager.checkSignatures(callingUid, Process.myUid()) ==
                PackageManager.SIGNATURE_MATCH
        } catch (e: Exception) {
            false
        }
    }

    private fun providers(): List<ProviderInfo> = listOf(
        ProviderInfo("klipy", "KLIPY",
            Contract.KINDS_GIF or Contract.KINDS_STICKER or Contract.KINDS_MEME or Contract.KINDS_ANIMATED_EMOJI,
            Contract.CAP_SEARCH or Contract.CAP_TRENDING,
            listOf("api_key"), key("klipy") != null, true, "Powered by KLIPY"),
        ProviderInfo("giphy", "GIPHY",
            Contract.KINDS_GIF or Contract.KINDS_STICKER,
            Contract.CAP_SEARCH or Contract.CAP_TRENDING,
            listOf("api_key"), key("giphy") != null, true, "Powered by GIPHY")
    )

    private fun page(provider: String, kind: Int, query: String?, pos: String?, rawLimit: Int): ParsedPage {
        val limit = rawLimit.coerceIn(1, 50)
        val k = key(provider) ?: throw GifException(Contract.ERR_NOT_CONFIGURED,
            "Add your $provider API key in TypeMova GIF settings")
        return when (provider) {
            "klipy" -> KlipyClient(k).let { if (query == null) it.trending(kind, pos, limit) else it.search(kind, query, pos, limit) }
            "giphy" -> GiphyClient(k).let { if (query == null) it.trending(kind, pos, limit) else it.search(kind, query, pos, limit) }
            else -> throw GifException(Contract.ERR_BAD_REQUEST, "Unknown provider $provider")
        }
    }

    private fun toItems(provider: String, page: ParsedPage): List<GifItem> = page.items.map {
        GifItem(it.id, provider, it.kind,
            "content://app.typemova.keyboard.gif.thumbs/${Uri.encode(it.previewUrl)}",
            it.width, it.height, false, it.attribution, it.mediaUrl)
    }

    private fun run(requestId: Int, cb: IGifCallback, block: () -> Unit) {
        if (!callerAllowed()) {
            runCatching { cb.onError(requestId, Contract.ERR_DENIED, "Caller not trusted") }
            return
        }
        io.execute {
            try { block() } catch (e: GifException) {
                runCatching { cb.onError(requestId, e.code, e.message) }
            } catch (e: Exception) {
                runCatching { cb.onError(requestId, Contract.ERR_OTHER, e.message) }
            }
        }
    }

    private val binder = object : IGifEngine.Stub() {
        override fun getContractVersion(): Int = Contract.VERSION
        override fun listProviders(): List<ProviderInfo> =
            if (callerAllowed()) providers() else emptyList()
        override fun hasCredential(provider: String): Boolean =
            callerAllowed() && key(provider) != null
        override fun setCredential(provider: String, field: String, value: String): Boolean {
            if (!callerAllowed() || field != "api_key") return false
            prefs.edit().putString("key_$provider", value.trim().take(512)).apply(); return true
        }
        override fun clearCredential(provider: String) {
            if (callerAllowed()) prefs.edit().remove("key_$provider").apply()
        }
        override fun getCredential(provider: String, field: String): String? =
            if (callerAllowed() && field == "api_key") key(provider) else null

        override fun search(requestId: Int, provider: String, query: String, pos: String?, limit: Int, cb: IGifCallback) =
            searchKind(requestId, provider, Contract.KIND_GIF, query, pos, limit, cb)
        override fun trending(requestId: Int, provider: String, pos: String?, limit: Int, cb: IGifCallback) =
            trendingKind(requestId, provider, Contract.KIND_GIF, pos, limit, cb)
        override fun searchKind(requestId: Int, provider: String, kind: Int, query: String, pos: String?, limit: Int, cb: IGifCallback) =
            run(requestId, cb) { val p = page(provider, kind, query, pos, limit); cb.onItems(requestId, toItems(provider, p), p.nextPos) }
        override fun trendingKind(requestId: Int, provider: String, kind: Int, pos: String?, limit: Int, cb: IGifCallback) =
            run(requestId, cb) { val p = page(provider, kind, null, pos, limit); cb.onItems(requestId, toItems(provider, p), p.nextPos) }
        override fun listPacks(requestId: Int, provider: String, pos: String?, limit: Int, cb: IGifCallback) =
            run(requestId, cb) { cb.onItems(requestId, emptyList(), null) } // packs: V2, honest empty
        override fun getPack(requestId: Int, provider: String, packId: String, pos: String?, limit: Int, cb: IGifCallback) =
            run(requestId, cb) { cb.onItems(requestId, emptyList(), null) }
        override fun cancel(requestId: Int) { /* in-flight HTTP not interruptible in skeleton */ }

        override fun fetch(requestId: Int, item: GifItem, cb: IGifCallback) = run(requestId, cb) {
            val url = item.extra ?: throw GifException(Contract.ERR_BAD_REQUEST, "Missing media reference")
            val dir = File(cacheDir, "media").apply { mkdirs() }
            val file = File(dir, url.hashCode().toString())
            if (!file.exists()) {
                if (!SafeDownload.downloadToFile(url, file, SafeDownload.MAX_MEDIA_BYTES) ||
                    !cachePolicy.fits(file.length())
                ) {
                    file.delete()
                    throw GifException(Contract.ERR_OTHER, "Media download failed or too large")
                }
                evict(dir, file.name)
            }
            val mime = when {
                url.contains(".webp") -> "image/webp"
                url.contains(".png") -> "image/png"
                else -> "image/gif"
            }
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            cb.onFetched(requestId, pfd, mime, item.width, item.height)
        }
    }

    private fun evict(dir: File, keep: String) {
        val entries = dir.listFiles()?.map {
            CachePolicy.Entry(it.name, it.length(), it.lastModified())
        } ?: return
        cachePolicy.evictions(entries, keep).forEach { File(dir, it).delete() }
    }

    override fun onBind(intent: Intent?): IBinder = binder
}
