// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.phonetic

import android.content.Context
import android.os.Handler
import android.os.Looper
import helium314.keyboard.latin.utils.ExecutorUtils
import helium314.keyboard.latin.utils.Log
import java.io.File

/**
 * Android persistence seam for [LearnedWords]: one JSON file in filesDir
 * (same place UserHistoryDictionary lives, so backup/restore and the
 * direct-boot limits match the existing typing history exactly).
 *
 * Singleton per process: InputLogic (learn/lookup), the learned-words
 * settings screen (erase) and backup restore (reload) must all see the
 * same in-memory copy, or a later save would silently overwrite an erase
 * or a restored file.
 *
 * Writes are coalesced (2s after the last learn) and atomic (tmp file +
 * rename) on the keyboard background executor. Erase saves immediately:
 * a privacy action must be durable before the user leaves the screen.
 * Load is lazy on first use; the file is capped (2000 pairs/pack) and
 * a corrupt file degrades to an empty store, never a crash.
 */
class LearnedWordsFileStore private constructor(context: Context) : LearnedStore {

    private val appContext = context.applicationContext
    private val lock = Any()
    private var words: LearnedWords? = null
    private val handler = Handler(Looper.getMainLooper())
    private val pendingSave = Runnable { saveNow() }

    private fun file(): File = File(appContext.filesDir, FILE_NAME)

    /** Caller must hold [lock]. */
    private fun loaded(): LearnedWords {
        words?.let { return it }
        val loaded = try {
            val f = file()
            // fixes16: cap before read -- corrupt/restored giant file must
            // not OOM or stall first phonetic keystroke (2000/pack x13 serialises well under this)
            if (f.isFile && f.length() <= MAX_FILE_BYTES) LearnedWords.deserialize(f.readText(Charsets.UTF_8))
            else LearnedWords()
        } catch (t: Throwable) {
            Log.w(TAG, "could not load learned phonetic words, starting empty", t)
            LearnedWords()
        }
        words = loaded
        return loaded
    }

    override fun lookup(packId: String, roman: String, nowMs: Long): List<LearnedEntry> =
        synchronized(lock) { loaded().lookup(packId, roman, nowMs) }

    override fun record(
        packId: String, roman: String, native: String,
        kind: LearnKind, nowMs: Long, context: LearnContext,
    ): Boolean {
        val learned = synchronized(lock) {
            loaded().learn(packId, roman, native, kind, nowMs, context)
        }
        if (learned) scheduleSave()
        return learned
    }

    fun totalCount(): Int = synchronized(lock) { loaded().totalSize() }

    fun packCount(packId: String): Int = synchronized(lock) { loaded().packSize(packId) }

    /** Erase one pack's learned words; durable before returning. */
    fun erasePack(packId: String) {
        synchronized(lock) { loaded().erasePack(packId) }
        saveNow()
    }

    /** Erase every pack's learned words; durable before returning. */
    fun eraseAll() {
        synchronized(lock) { loaded().eraseAll() }
        saveNow()
    }

    /**
     * Drop the in-memory copy and re-read the file. Backup restore calls
     * this after replacing the file, so the next save cannot clobber the
     * restored data with the pre-restore copy.
     */
    fun reloadFromDisk() {
        handler.removeCallbacks(pendingSave)
        synchronized(lock) { words = null }
    }

    private fun scheduleSave() {
        handler.removeCallbacks(pendingSave)
        handler.postDelayed(pendingSave, SAVE_DELAY_MS)
    }

    private fun saveNow() {
        handler.removeCallbacks(pendingSave)
        val json = synchronized(lock) { loaded().serialize() }
        ExecutorUtils.getBackgroundExecutor(ExecutorUtils.KEYBOARD).execute {
            try {
                val target = file()
                val tmp = File(target.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(json, Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    // rename can fail across filesystems / on some OEM builds
                    target.writeText(json, Charsets.UTF_8)
                    tmp.delete()
                }
            } catch (t: Throwable) {
                Log.w(TAG, "could not save learned phonetic words", t)
            }
        }
    }

    companion object {
        /** Backup/restore matches this name (TYPING_HISTORY category). */
        const val FILE_NAME = "phonetic_learned_words.json"
        private const val TAG = "LearnedWordsFileStore"
        private const val SAVE_DELAY_MS = 2_000L
        private const val MAX_FILE_BYTES = 4_000_000L

        @Volatile
        private var instance: LearnedWordsFileStore? = null

        fun get(context: Context): LearnedWordsFileStore =
            instance ?: synchronized(this) {
                instance ?: LearnedWordsFileStore(context).also { instance = it }
            }
    }
}
