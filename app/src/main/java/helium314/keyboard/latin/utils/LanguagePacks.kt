// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Language packs: resource-only APKs that hold the translated UI strings of one app build.
 * They are loaded on Android 11+ with [ResourcesLoader], which overlays the app's own resources
 * for every lookup path (Compose, XML, getString, plurals, arrays).
 *
 * A pack reuses the resource IDs of exactly one build (tools/build_language_pack.py), so its
 * versionName carries that build's resource table checksum and its locale:
 * `<versionName>;res=<crc32 of resources.arsc, hex>;locale=<values folder suffix>`.
 * Packs whose package name or checksum differ from the running app are never loaded, and are deleted
 * once the app was updated. A pack may only hold strings: nothing but a manifest, a resource
 * table with string, plurals and array resources, and optional signature files, so it cannot
 * replace layouts, drawables or values. Size/entry/string caps, a protected-string count and a
 * signer check (inspect) plus a trust warning before install are the H4 layer; see
 * docs/security/LANGUAGE-PACK-TRUST.md.
 */
object LanguagePacks {
    private const val TAG = "LanguagePacks"
    private const val DIR = "language_packs"
    private val ALLOWED_TYPES = setOf("string", "plurals", "array")

    // H4 size caps. Real numbers (2026-12-21): the app has 1,721 English
    // strings, the longest is 3,647 chars (Hindi), all of them together
    // are ~55k chars, and a pack is one locale of that. Every cap sits
    // far above a real pack and far below a memory-exhaustion file.
    const val MAX_PACK_BYTES = 8L * 1024 * 1024 // whole .apk file
    const val MAX_ENTRIES = 4096 // string/plurals/array entries present
    const val MAX_STRING_CHARS = 8192 // any single string
    const val MAX_TOTAL_STRING_CHARS = 1_000_000 // sum over the string pool

    /**
     * Security-critical strings a pack must never silently reword:
     * consent/disclosure, API-key entry, delete confirmations, backup
     * warnings, permission prompts, and the language-pack UI itself.
     * A pack that overrides any of these is named in the trust warning
     * with the exact count (see docs/security/LANGUAGE-PACK-TRUST.md
     * for why unsigned packs are warned about, not yet rejected:
     * every existing pack is unsigned and translates all strings, so
     * rejecting on this list today would break all of them).
     */
    private val PROTECTED_STRING_IDS = intArrayOf(
        R.string.writing_disclosure_cloud, R.string.writing_disclosure_ondevice,
        R.string.writing_no_key_rule_disclosure, R.string.writing_presend_disclosure_title,
        R.string.writing_presend_disclosure_summary,
        R.string.gemini_api_key_title, R.string.gemini_api_key_summary,
        R.string.gemini_api_key_hint, R.string.get_api_key, R.string.get_groq_key,
        R.string.gif_enter_api_key, R.string.gif_api_key_saved,
        R.string.gif_api_key_cleared, R.string.gif_get_api_key, R.string.proofread_no_api_key,
        R.string.backup_api_keys_warning_title, R.string.backup_api_keys_warning_message,
        R.string.backup_api_keys_warning_confirm, R.string.backup_category_api_keys,
        R.string.backup_restore_title, R.string.backup_restore_message,
        R.string.delete, R.string.delete_confirmation,
        R.string.text_expander_delete_confirm_title, R.string.text_expander_delete_confirm_message,
        R.string.storage_delete_confirm_title, R.string.storage_delete_confirm_message,
        R.string.delete_handwriting_model, R.string.delete_layout,
        R.string.mic_permission_title, R.string.mic_permission_prompt,
        R.string.ocr_camera_permission_required, R.string.ocr_camera_permission_desc,
        R.string.language_pack_title, R.string.language_pack_dialog_title,
        R.string.language_pack_dialog_message, R.string.language_pack_invalid,
        R.string.language_pack_wrong_build, R.string.language_pack_download_failed,
    )
    const val RELEASES_URL = "https://github.com/LeanBitLab/LeanType-Language-Packs/releases"

    enum class Result { OK, INVALID, WRONG_BUILD, DOWNLOAD_FAILED, TOO_LARGE }

    /**
     * What the trust warning needs to know about a staged pack before
     * the user decides. [protectedOverrides] counts PROTECTED_STRING_IDS
     * entries the pack carries; [officiallySigned] is true only when
     * every signing certificate is a pinned LeanBitLab/TypeMova key
     * (PluginTrust). Existing packs are unsigned, so false is normal
     * today and means "warn", not "reject".
     */
    data class Inspection(
        val result: Result,
        val locale: String? = null,
        val entryCount: Int = 0,
        val protectedOverrides: Int = 0,
        val officiallySigned: Boolean = false,
        val signerSha256: String? = null,
    )

    private var loader: Any? = null // ResourcesLoader, typed as Any to keep this class loadable below API 30
    private var resChecksum: String? = null

    val isSupported get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /** Device-protected, so packs also load before the first unlock (direct boot). */
    private fun packsDir(context: Context): File {
        val storageContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
            context.createDeviceProtectedStorageContext() else context
        return File(storageContext.filesDir, DIR)
    }

    /** Adds the pack loader to the application resources and every activity created later. */
    fun init(app: Application) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val packLoader = ResourcesLoader()
        loader = packLoader
        reload(app)
        app.resources.addLoaders(packLoader)
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
                apply(activity.resources)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun apply(resources: Resources) {
        val packLoader = loader as? ResourcesLoader ?: return
        resources.addLoaders(packLoader) // no-op if the loader is already there
    }

    /** Values folder suffixes that can translate the current app language, best match first. */
    fun wantedLocales(context: Context): List<String> {
        val tag = context.prefs().getString(Settings.PREF_APP_LANGUAGE, Defaults.PREF_APP_LANGUAGE) ?: ""
        val locale = if (tag.isEmpty() || tag == "system") Resources.getSystem().configuration.locales[0]
            else LocaleUtils.parseLocale(tag)
        if (locale.language == "en") return emptyList()
        return listOfNotNull(locale.country.takeIf { it.isNotEmpty() }?.let { "${locale.language}-r$it" }, locale.language)
    }

    /** Whether a pack is of use: one is installed, or this build has no translation for the app language. */
    fun isNeeded(context: Context): Boolean {
        if (!isSupported) return false
        val wanted = wantedLocales(context)
        if (wanted.isEmpty()) return false
        return installedPack(context) != null || wanted.none { hasBuiltInTranslation(context, it) }
    }

    /** Builds with all translations return a translated string here, English-only builds fall back to English. */
    private fun hasBuiltInTranslation(context: Context, locale: String): Boolean {
        fun title(tag: String) = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        ).getString(R.string.language_pack_title)
        return title(locale.replace("-r", "-")) != title("en")
    }

    fun displayName(context: Context): String {
        val locale = wantedLocales(context).lastOrNull()?.let { Locale(it) } ?: return ""
        return locale.getDisplayName(locale).replaceFirstChar { it.uppercase(locale) }
    }

    /** The installed pack that translates the current app language, if any. */
    fun installedPack(context: Context): File? =
        wantedLocales(context).map { File(packsDir(context), "$it.apk") }.firstOrNull { it.isFile }

    fun remove(context: Context) {
        installedPack(context)?.delete()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) reload(context)
    }

    /** All installed packs, whatever the current app language. */
    fun installedPacks(context: Context): List<File> =
        packsDir(context).listFiles { f -> f.isFile && f.name.endsWith(".apk") }.orEmpty().sortedBy { it.name }

    /** Removes one installed pack, e.g. from the storage screen. */
    fun remove(context: Context, pack: File) {
        pack.delete()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) reload(context)
    }

    /** Copies at most [MAX_PACK_BYTES] + 1 bytes; returns bytes copied, or -1 over the cap. */
    private fun copyCapped(input: InputStream, file: File, onProgress: (Float) -> Unit = {}, total: Long = -1): Long {
        var copied = 0L
        file.outputStream().use { output ->
            val buffer = ByteArray(16384)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                copied += read
                if (copied > MAX_PACK_BYTES) return -1
                output.write(buffer, 0, read)
                if (total > 0) onProgress((copied.toFloat() / total).coerceAtMost(1f))
            }
        }
        return copied
    }

    /**
     * Stage an imported pack for the trust warning: copies it (capped)
     * and inspects it without installing. The caller shows the warning,
     * then calls [confirmInstall] or [discardStaged]. A non-OK
     * inspection has already deleted the staged file.
     */
    fun stageImport(context: Context, uri: Uri): Pair<Inspection, File?> {
        val temp = File(context.cacheDir, "language_pack_import.apk")
        val input = context.contentResolver.openInputStream(uri)
            ?: return Inspection(Result.INVALID) to null
        val copied = input.use { copyCapped(it, temp) }
        if (copied < 0) {
            temp.delete()
            return Inspection(Result.TOO_LARGE) to null
        }
        val inspection = inspect(context, temp)
        if (inspection.result != Result.OK) {
            temp.delete()
            return inspection to null
        }
        return inspection to temp
    }

    fun importFromUri(context: Context, uri: Uri): Result {
        val (inspection, staged) = stageImport(context, uri)
        return if (staged == null) inspection.result else confirmInstall(context, staged)
    }

    /** Installs a staged pack the user confirmed in the trust warning. Re-inspects first. */
    fun confirmInstall(context: Context, staged: File): Result = install(context, staged)

    fun discardStaged(staged: File?) {
        staged?.delete()
    }

    fun download(context: Context, onProgress: (Float) -> Unit): Result {
        val (inspection, staged) = stageDownload(context, onProgress)
        return if (staged == null) inspection.result else confirmInstall(context, staged)
    }

    /**
     * Downloads the pack for the current app language that was built for
     * this exact app build, staged for the trust warning like an import:
     * a download is not trusted just because it came over HTTPS.
     */
    fun stageDownload(context: Context, onProgress: (Float) -> Unit): Pair<Inspection, File?> {
        val tag = "${appVersionName(context)}-${appChecksum(context)}"
        val temp = File(context.cacheDir, "language_pack_download.apk")
        for (locale in wantedLocales(context)) {
            val url = "$RELEASES_URL/download/$tag/$locale.apk"
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.setRequestProperty("User-Agent", "LeanType")
                conn.connectTimeout = 10_000
                conn.readTimeout = 20_000
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    Log.i(TAG, "no pack at $url (${conn.responseCode})")
                    conn.disconnect()
                    continue
                }
                val length = conn.contentLengthLong
                if (length > MAX_PACK_BYTES) {
                    Log.w(TAG, "pack at $url declares $length bytes, over the cap")
                    conn.disconnect()
                    return Inspection(Result.TOO_LARGE) to null
                }
                val copied = conn.inputStream.use { copyCapped(it, temp, onProgress, length) }
                conn.disconnect()
                if (copied < 0) {
                    temp.delete()
                    return Inspection(Result.TOO_LARGE) to null
                }
                val inspection = inspect(context, temp)
                if (inspection.result != Result.OK) {
                    temp.delete()
                    return inspection to null
                }
                return inspection to temp
            } catch (e: Exception) {
                Log.w(TAG, "download of $url failed", e)
            }
        }
        return Inspection(Result.DOWNLOAD_FAILED) to null
    }

    private fun install(context: Context, file: File): Result {
        val inspection = inspect(context, file)
        if (inspection.result != Result.OK) {
            file.delete()
            return inspection.result
        }
        val dir = packsDir(context).apply { mkdirs() }
        file.copyTo(File(dir, "${inspection.locale}.apk"), overwrite = true)
        file.delete()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) reload(context)
        return Result.OK
    }

    /** Full H4 inspection: caps, build match, string-only, protected overrides, signer. */
    fun inspect(context: Context, pack: File): Inspection {
        if (pack.length() > MAX_PACK_BYTES) return Inspection(Result.TOO_LARGE)
        val info = context.packageManager.getPackageArchiveInfo(pack.absolutePath, 0)
            ?: return Inspection(Result.INVALID)
        val fields = info.versionName.orEmpty().split(";").drop(1)
            .mapNotNull { it.split("=", limit = 2).takeIf { kv -> kv.size == 2 } }.associate { it[0] to it[1] }
        val locale = fields["locale"]
        if (locale == null || !locale.matches(Regex("[a-z]{2,3}(-r[A-Z]{2})?"))) return Inspection(Result.INVALID)
        if (info.packageName != context.packageName || fields["res"] != appChecksum(context)) {
            Log.w(TAG, "${pack.name} is for ${info.packageName} ${info.versionName}, app is ${context.packageName} ${appChecksum(context)}")
            return Inspection(Result.WRONG_BUILD)
        }
        val stats = arscStats(pack) ?: return Inspection(Result.INVALID)
        if (!ALLOWED_TYPES.containsAll(stats.types)) {
            Log.w(TAG, "${pack.name} holds more than strings: ${stats.types}")
            return Inspection(Result.INVALID)
        }
        if (stats.entryCount > MAX_ENTRIES || stats.maxStringChars > MAX_STRING_CHARS ||
            stats.totalStringChars > MAX_TOTAL_STRING_CHARS
        ) {
            Log.w(TAG, "${pack.name} over caps: entries=${stats.entryCount} " +
                "maxString=${stats.maxStringChars} totalChars=${stats.totalStringChars}")
            return Inspection(Result.TOO_LARGE)
        }
        val signers = signerDigests(context, pack)
        return Inspection(
            result = Result.OK,
            locale = locale,
            entryCount = stats.entryCount,
            protectedOverrides = stats.protectedOverrides,
            officiallySigned = signers.isNotEmpty() && signers.all { it in PluginTrust.CERTIFICATES },
            signerSha256 = signers.firstOrNull(),
        )
    }

    /** SHA-256 of each signing certificate, empty for an unsigned pack (the normal case today). */
    private fun signerDigests(context: Context, pack: File): List<String> = try {
        // same archive-reading approach as PluginTrust: GET_SIGNING_CERTIFICATES
        // is ignored for uninstalled APKs on several Android versions
        @Suppress("DEPRECATION")
        context.packageManager
            .getPackageArchiveInfo(pack.absolutePath, PackageManager.GET_SIGNATURES)
            ?.signatures.orEmpty()
            .map { sig ->
                MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }
    } catch (e: Exception) {
        Log.w(TAG, "can't read signer of ${pack.name}", e)
        emptyList()
    }

    private data class ArscStats(
        val types: Set<String>,
        val entryCount: Int,
        val maxStringChars: Int,
        val totalStringChars: Long,
        val protectedOverrides: Int,
    )

    /** Null if the zip/arsc is malformed or holds anything but manifest + resource table. */
    private fun arscStats(pack: File): ArscStats? = try {
        ZipFile(pack).use { zip ->
            val entries = zip.entries().asSequence().toList()
            val names = entries.map { it.name }.toSet()
            // manifest + resource table, plus optional APK signature files
            // (META-INF/*.MF|*.SF|*.RSA|*.DSA|*.EC) on officially signed packs;
            // anything else (code, layouts, extra data) is refused
            val signatureEntry = Regex("META-INF/[^/]+\\.(MF|SF|RSA|DSA|EC)")
            if (!names.containsAll(setOf("AndroidManifest.xml", "resources.arsc")) ||
                !names.all { it == "AndroidManifest.xml" || it == "resources.arsc" || signatureEntry.matches(it) }
            ) return null
            // declared sizes first: a zip bomb is rejected before decompression
            if (entries.any { it.size > MAX_PACK_BYTES }) return null
            val arscEntry = zip.getEntry("resources.arsc")
            if (arscEntry.size < 0 || arscEntry.size > MAX_PACK_BYTES) return null
            val arsc = zip.getInputStream(arscEntry).use { it.readBytes() }
            if (arsc.size.toLong() > MAX_PACK_BYTES) return null
            parseArsc(arsc)
        }
    } catch (e: Exception) {
        Log.w(TAG, "can't read ${pack.name}", e)
        null
    }

    /**
     * Parses a resources.arsc for types, present-entry count, string-pool
     * sizes and protected-string overrides. Entry presence: in a type
     * chunk (0x0201) the offset table starts after the header; an offset
     * of 0xFFFFFFFF (NO_ENTRY) means the pack does not carry that entry.
     * The protected set is matched by entry index within the "string"
     * type, which is the low 16 bits of the R.string id (packs reuse
     * this build's ids via --stable-ids, and the res checksum check
     * above proves they do).
     */
    private fun parseArsc(arsc: ByteArray): ArscStats? {
        val buf = ByteBuffer.wrap(arsc).order(ByteOrder.LITTLE_ENDIAN)
        fun u16(at: Int) = buf.getShort(at).toInt() and 0xffff
        if (arsc.size < 12 || u16(0) != 0x0002) return null // RES_TABLE_TYPE
        val protectedIndices = PROTECTED_STRING_IDS.map { it and 0xffff }.toSet()
        val types = mutableSetOf<String>()
        var entryCount = 0
        val protectedSeen = mutableSetOf<Int>()
        var maxStringChars = 0
        var totalStringChars = 0L
        var pos = u16(2)
        while (pos + 8 <= arsc.size) {
            val size = buf.getInt(pos + 4)
            if (size < 8 || size > arsc.size - pos) return null
            when (u16(pos)) {
                0x0001 -> { // global string pool: every string value lives here
                    val pool = stringPool(buf, pos) ?: return null
                    for (s in pool) {
                        if (s.length > maxStringChars) maxStringChars = s.length
                        totalStringChars += s.length
                    }
                }
                0x0200 -> { // RES_TABLE_PACKAGE_TYPE
                    val typeNames = stringPool(buf, pos + buf.getInt(pos + 268)) ?: return null
                    val end = pos + size
                    var chunk = pos + u16(pos + 2)
                    while (chunk + 8 <= end) {
                        val chunkSize = buf.getInt(chunk + 4)
                        if (chunkSize < 8 || chunkSize > end - chunk) return null
                        if (u16(chunk) == 0x0201 || u16(chunk) == 0x0202) {
                            val typeName = typeNames.getOrNull((buf.get(chunk + 8).toInt() and 0xff) - 1)
                                ?: return null
                            types += typeName
                            if (u16(chunk) == 0x0201) { // type chunk: count present entries
                                val count = buf.getInt(chunk + 12)
                                val offsetsAt = chunk + u16(chunk + 2)
                                if (count < 0 || offsetsAt + 4L * count > chunk + chunkSize) return null
                                for (i in 0 until count) {
                                    if (buf.getInt(offsetsAt + 4 * i) == -1) continue // NO_ENTRY
                                    entryCount++
                                    if (typeName == "string" && i in protectedIndices) protectedSeen += i
                                }
                            }
                        }
                        chunk += chunkSize
                    }
                }
            }
            pos += size
        }
        return ArscStats(types, entryCount, maxStringChars, totalStringChars, protectedSeen.size)
    }


    private fun stringPool(buf: ByteBuffer, at: Int): List<String>? {
        if (at < 0 || at + 28 > buf.limit() || buf.getShort(at).toInt() != 0x0001) return null
        val count = buf.getInt(at + 8)
        val utf8 = buf.getInt(at + 16) and 0x100 != 0
        val strings = at + buf.getInt(at + 20)
        val offsets = at + (buf.getShort(at + 2).toInt() and 0xffff)
        if (count < 0 || offsets + 4L * count > buf.limit()) return null
        return (0 until count).map { i ->
            var p = strings + buf.getInt(offsets + 4 * i)
            if (utf8) {
                // char count, then byte count: each 1 byte, or 2 if the high bit is set
                if (p < 0 || p + 2 > buf.limit()) return null
                p += if (buf.get(p).toInt() and 0x80 != 0) 2 else 1
                var len = buf.get(p).toInt() and 0xff
                if (len and 0x80 != 0) { len = (len and 0x7f shl 8) or (buf.get(p + 1).toInt() and 0xff); p++ }
                p++
                if (len < 0 || p + len > buf.limit()) return null
                String(ByteArray(len) { buf.get(p + it) }, Charsets.UTF_8)
            } else {
                var len = buf.getShort(p).toInt() and 0xffff
                if (len and 0x8000 != 0) { len = (len and 0x7fff shl 16) or (buf.getShort(p + 2).toInt() and 0xffff); p += 2 }
                p += 2
                if (len > (buf.limit() - p) / 2) return null // don't allocate what a damaged file claims
                String(CharArray(len) { buf.getChar(p + 2 * it) })
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun reload(context: Context) {
        val packLoader = loader as? ResourcesLoader ?: return
        val providers = packsDir(context).listFiles { f -> f.isFile && f.name.endsWith(".apk") }.orEmpty()
            .sortedBy { it.name }
            .mapNotNull { pack ->
                if (inspect(context, pack).result != Result.OK) {
                    // packs are installed only after a check, so this one is from an older app build
                    Log.i(TAG, "deleting ${pack.name}, it does not fit this build")
                    pack.delete()
                    return@mapNotNull null
                }
                Log.i(TAG, "loading ${pack.name}")
                ParcelFileDescriptor.open(pack, ParcelFileDescriptor.MODE_READ_ONLY).use { ResourcesProvider.loadFromApk(it) }
            }
        // replaced providers are not closed: resources may still reference them until they are rebuilt
        packLoader.setProviders(providers)
    }

    private fun appVersionName(context: Context) =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    /** CRC32 of the app's resources.arsc, read from the zip directory (no decompression). */
    private fun appChecksum(context: Context): String = resChecksum ?: ZipFile(context.applicationInfo.sourceDir).use {
        "%08x".format(it.getEntry("resources.arsc").crc)
    }.also { resChecksum = it }
}
