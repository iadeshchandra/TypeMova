// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.database

import android.content.ContentValues
import android.content.Context
import android.os.SystemClock
import helium314.keyboard.latin.ClipboardHistoryEntry
import app.typemova.keyboard.clipboard.ClipFolder
import app.typemova.keyboard.clipboard.ClipBulkMove
import app.typemova.keyboard.clipboard.FolderPolicy
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Log

/*
 possible extension for later: allow non-text
 setting whether to allow it at all (because it could be slow with large files)
 separate retention time setting
 add mime type column
 add file name column
 add hash column (sha 256) for quick unique check (check full content on hash conflict)
 more sophisticated content loading: some getContent that reads the file, with cache
 async file reads and writes
 caches should be dropped on low memory
 */

/** Class providing cached access to the clipboard table */
// currently we should not need to worry about synchronizing access (though maybe we could addClip in a coroutine, then it might be relevant)
class ClipboardDao private constructor(private val db: Database) {
    interface Listener {
        fun onClipInserted(position: Int)
        fun onClipsRemoved(position: Int, count: Int)
        fun onClipMoved(oldPosition: Int, newPosition: Int)
        fun onClipChanged(position: Int) {}
    }

    var listener: Listener? = null

    var isClosed = false
        private set

    // we clean up old clips when a new clip is added, but not too frequently
    private var lastClearOldClips = 0L

    // cache is loaded at start and never dropped
    private val cache = mutableListOf<ClipboardHistoryEntry>().apply {
        db.readableDatabase.query(
            TABLE,
            arrayOf(COLUMN_ID, COLUMN_TIMESTAMP, COLUMN_PINNED, COLUMN_TEXT, COLUMN_IMAGE_URI, COLUMN_FOLDER_ID),
            null,
            null,
            null,
            null,
            "$COLUMN_TIMESTAMP DESC"
        ).use {
            while (it.moveToNext()) {
                val text = it.getString(3) ?: ""
                val imageUri = if (it.isNull(4)) null else it.getString(4)
                val folderId = if (it.isNull(5)) null else it.getLong(5)
                add(ClipboardHistoryEntry(it.getLong(0), it.getLong(1), it.getInt(2) != 0, text, imageUri, folderId))
            }
        }
        sort()
    }

    // TypeMova Phase 3.5: user folders, cached like clips. Folder rows are
    // labels only; deleting one unfiles its clips, never deletes them.
    private val folderCache = mutableListOf<ClipFolder>().apply {
        db.readableDatabase.query(
            FOLDERS_TABLE, arrayOf(COLUMN_ID, FOLDER_COLUMN_NAME), null, null, null, null,
            "$FOLDER_COLUMN_NAME COLLATE NOCASE ASC"
        ).use {
            while (it.moveToNext()) add(ClipFolder(it.getLong(0), it.getString(1) ?: ""))
        }
    }

    @Synchronized
    fun getFolders(): List<ClipFolder> = folderCache.toList()

    /** Creates a folder, or returns the existing one with the same name. Null if the name is invalid. */
    @Synchronized
    fun createFolder(rawName: String): ClipFolder? {
        val name = FolderPolicy.normalizeName(rawName) ?: return null
        folderCache.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return it }
        val cv = ContentValues(2)
        cv.put(FOLDER_COLUMN_NAME, name)
        cv.put(FOLDER_COLUMN_CREATED, System.currentTimeMillis())
        val rowId = db.writableDatabase.insert(FOLDERS_TABLE, null, cv)
        if (rowId < 0) return folderCache.firstOrNull { it.name.equals(name, ignoreCase = true) }
        val folder = ClipFolder(rowId, name)
        folderCache.add(folder)
        folderCache.sortBy { it.name.lowercase() }
        return folder
    }

    @Synchronized
    fun renameFolder(id: Long, rawName: String): Boolean {
        val name = FolderPolicy.normalizeName(rawName) ?: return false
        if (FolderPolicy.isDuplicate(name, folderCache, excludeId = id)) return false
        val index = folderCache.indexOfFirst { it.id == id }
        if (index < 0) return false
        val cv = ContentValues(1)
        cv.put(FOLDER_COLUMN_NAME, name)
        db.writableDatabase.update(FOLDERS_TABLE, cv, "$COLUMN_ID = $id", null)
        folderCache[index] = ClipFolder(id, name)
        folderCache.sortBy { it.name.lowercase() }
        return true
    }

    /** Deletes the folder label only; its clips fall back to unfiled and are kept. */
    @Synchronized
    fun deleteFolder(id: Long) {
        cache.forEach { if (it.folderId == id) it.folderId = null }
        val cv = ContentValues(1)
        cv.putNull(COLUMN_FOLDER_ID)
        db.writableDatabase.update(TABLE, cv, "$COLUMN_FOLDER_ID = $id", null)
        db.writableDatabase.delete(FOLDERS_TABLE, "$COLUMN_ID = $id", null)
        folderCache.removeAll { it.id == id }
    }

    @Synchronized
    fun setClipFolder(clipId: Long, folderId: Long?) {
        val entry = cache.firstOrNull { it.id == clipId } ?: return
        if (folderId != null && folderCache.none { it.id == folderId }) return
        entry.folderId = folderId
        val cv = ContentValues(1)
        if (folderId == null) cv.putNull(COLUMN_FOLDER_ID) else cv.put(COLUMN_FOLDER_ID, folderId)
        db.writableDatabase.update(TABLE, cv, "$COLUMN_ID = ${entry.id}", null)
        val pos = cache.indexOf(entry)
        if (pos != -1) listener?.onClipChanged(pos)
    }

    /**
     * Batch B: move many clips to [folderId] (null = unfile) in one update.
     * Planning is pure ([ClipBulkMove.plan]): an unknown target folder moves
     * nothing, unknown clip ids are skipped, clips already filed there are
     * not rewritten. Returns how many clips actually changed folder.
     */
    @Synchronized
    fun setClipsFolder(clipIds: Collection<Long>, folderId: Long?): Int {
        val plan = ClipBulkMove.plan(
            clipIds,
            folderId,
            folderCache.mapTo(HashSet()) { it.id },
            cache.associate { it.id to it.folderId }
        )
        if (plan.toMove.isEmpty()) return 0
        val cv = ContentValues(1)
        if (folderId == null) cv.putNull(COLUMN_FOLDER_ID) else cv.put(COLUMN_FOLDER_ID, folderId)
        val placeholders = plan.toMove.joinToString(",") { "?" }
        db.writableDatabase.update(
            TABLE, cv, "$COLUMN_ID IN ($placeholders)",
            plan.toMove.map { it.toString() }.toTypedArray()
        )
        val moved = plan.toMove.toSet()
        cache.forEachIndexed { pos, entry ->
            if (entry.id in moved) {
                entry.folderId = folderId
                listener?.onClipChanged(pos)
            }
        }
        return plan.toMove.size
    }

    @Synchronized
    fun addClip(timestamp: Long, pinned: Boolean, text: String, imageUri: String? = null) {
        clearOldClips()
        val existingIndex = cache.indexOfFirst { it.text == text && it.imageUri == imageUri }
        if (existingIndex >= 0 && cache[existingIndex].timeStamp == timestamp)
            return // nothing to do
        if (existingIndex >= 0) {
            updateTimestampAt(existingIndex, timestamp)
            return
        }
        insertNewEntry(timestamp, pinned, text, imageUri)
    }

    @Synchronized
    private fun insertNewEntry(timestamp: Long, pinned: Boolean, text: String, imageUri: String?) {
        val cv = ContentValues(4)
        cv.put(COLUMN_TIMESTAMP, timestamp)
        cv.put(COLUMN_PINNED, pinned)
        cv.put(COLUMN_TEXT, text)
        if (imageUri != null) cv.put(COLUMN_IMAGE_URI, imageUri)
        val rowId = db.writableDatabase.insert(TABLE, null, cv)

        val entry = ClipboardHistoryEntry(rowId, timestamp, pinned, text, imageUri)
        cache.add(entry)
        cache.sort()
        listener?.onClipInserted(cache.indexOf(entry))
        trimToMaxEntries()
    }

    @Synchronized
    private fun updateTimestampAt(index: Int, timestamp: Long) {
        val entry = cache[index]
        entry.timeStamp = timestamp
        cache.sort()
        listener?.onClipMoved(index, cache.indexOf(entry))
        val cv = ContentValues(1)
        cv.put(COLUMN_TIMESTAMP, timestamp)
        db.writableDatabase.update(TABLE, cv, "$COLUMN_ID = ${entry.id}", null)
    }

    @Synchronized
    fun updateClipText(id: Long, newText: String) {
        val entry = cache.firstOrNull { it.id == id } ?: return
        entry.text = newText
        val cv = ContentValues(1)
        cv.put(COLUMN_TEXT, newText)
        db.writableDatabase.update(TABLE, cv, "$COLUMN_ID = ${entry.id}", null)
        val pos = cache.indexOf(entry)
        if (pos != -1) {
            listener?.onClipChanged(pos)
        }
    }

    @Synchronized
    fun isPinned(index: Int) = cache[index].isPinned

    @Synchronized
    fun getAt(index: Int) = cache[index]

    @Synchronized
    fun getClips(): List<ClipboardHistoryEntry> = cache.toList()

    @Synchronized
    fun get(id: Long) = cache.first { it.id == id }

    @Synchronized
    fun count() = cache.size

    @Synchronized
    fun sort() = cache.sort()

    @Synchronized
    fun togglePinned(id: Long) {
        val entry = cache.first { it.id == id }
        entry.isPinned = !entry.isPinned
        if (listener != null) {
            val oldPos = cache.indexOf(entry)
            cache.sort()
            val newPos = cache.indexOf(entry)
            listener?.onClipMoved(oldPos, newPos)
        } else {
            cache.sort()
        }
        val cv = ContentValues(1)
        cv.put(COLUMN_PINNED, entry.isPinned)
        db.writableDatabase.update(TABLE, cv, "$COLUMN_ID = ${entry.id}", null)
    }

    @Synchronized
    fun setPinned(id: Long, pinned: Boolean) {
        val entry = cache.firstOrNull { it.id == id } ?: return
        if (entry.isPinned == pinned) return
        entry.isPinned = pinned
        val cv = ContentValues(1)
        cv.put(COLUMN_PINNED, pinned)
        db.writableDatabase.update(TABLE, cv, "$COLUMN_ID = ${entry.id}", null)
    }

    // RecyclerView initiates this, so we don't call listener (or we'll get an IndexOutOfRangeException from RecyclerView)
    @Synchronized
    fun deleteClipAt(index: Int): ClipboardHistoryEntry? {
        if (index < 0 || index >= cache.size) return null
        val entry = cache[index]
        cache.remove(entry)
        db.writableDatabase.delete(TABLE, "$COLUMN_ID = ${entry.id}", null)
        return entry
    }

    @Synchronized
    fun deleteClipById(id: Long): ClipboardHistoryEntry? {
        val entry = cache.firstOrNull { it.id == id } ?: return null
        cache.remove(entry)
        db.writableDatabase.delete(TABLE, "$COLUMN_ID = ${entry.id}", null)
        return entry
    }

    /** Re-insert a previously deleted entry (for undo). */
    @Synchronized
    fun restoreClip(entry: ClipboardHistoryEntry) {
        val cv = ContentValues(5)
        cv.put(COLUMN_ID, entry.id)
        cv.put(COLUMN_TIMESTAMP, entry.timeStamp)
        cv.put(COLUMN_PINNED, entry.isPinned)
        cv.put(COLUMN_TEXT, entry.text)
        if (entry.imageUri != null) cv.put(COLUMN_IMAGE_URI, entry.imageUri)
        if (entry.folderId != null && folderCache.any { it.id == entry.folderId })
            cv.put(COLUMN_FOLDER_ID, entry.folderId)
        db.writableDatabase.insertWithOnConflict(TABLE, null, cv, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
        cache.add(entry)
        cache.sort()
        listener?.onClipInserted(cache.indexOf(entry))
    }

    @Synchronized
    fun clearOldClips(now: Boolean = false) {
        if (listener != null)
            return // never clear when clipboard is visible
        if (!now && lastClearOldClips > SystemClock.elapsedRealtime() - 5 * 1000)
            return

        lastClearOldClips = SystemClock.elapsedRealtime()
        trimToMaxEntries()
        val retentionTime = Settings.getValues()?.mClipboardHistoryRetentionTime ?: 121L
        if (retentionTime == 121L) return // no limit
        val minTime = System.currentTimeMillis() - retentionTime * 60 * 1000L
        if (!cache.removeAll { it.timeStamp < minTime && !it.isPinned })
            return // nothing was removed

        db.writableDatabase.delete(TABLE, "$COLUMN_TIMESTAMP < $minTime AND $COLUMN_PINNED = 0", null)
    }

    /** Removes the oldest unpinned clips above the entry limit. Pinned clips don't count. */
    private fun trimToMaxEntries() {
        if (listener != null)
            return // never clear when clipboard is visible
        val maxEntries = Settings.getValues()?.mClipboardHistoryMaxEntries ?: return
        if (maxEntries > 500) return
        val excessIds = cache.filterNot { it.isPinned }.sortedByDescending { it.timeStamp }
            .drop(maxEntries).map { it.id }.toSet()
        if (excessIds.isEmpty()) return
        cache.removeAll { it.id in excessIds }
        db.writableDatabase.delete(TABLE, "$COLUMN_ID IN (${excessIds.joinToString()})", null)
    }

    @Synchronized
    fun clearNonPinned() {
        if (listener != null) {
            val indicesToRemove = mutableListOf<Int>()
            cache.forEachIndexed { idx, clip ->
                if (!clip.isPinned)
                    indicesToRemove.add(idx)
            }
            if (indicesToRemove.isEmpty())
                return // nothing to remove
            cache.removeAll { !it.isPinned }
            listener?.onClipsRemoved(indicesToRemove[0], indicesToRemove.size)
        } else if (!cache.removeAll { !it.isPinned }) {
            return // no listener, nothing to remove
        }
        db.writableDatabase.delete(TABLE, "$COLUMN_PINNED = 0", null)
    }

    @Synchronized
    fun clear() {
        val size = cache.size
        if (size == 0) return
        cache.clear()
        listener?.onClipsRemoved(0, size)
        db.writableDatabase.delete(TABLE, null, null)
    }

    companion object {
        private const val TAG = "ClipboardDao"

        private const val TABLE = "CLIPBOARD"
        // it's possible timestamp is not unique, so we use a separate ID
        // ID is generated and returned on insert, see https://sqlite.org/rowidtable.html
        private const val COLUMN_ID = "ID"
        private const val COLUMN_TIMESTAMP = "TIMESTAMP"
        private const val COLUMN_PINNED = "PINNED"
        private const val COLUMN_TEXT = "TEXT" // we could enforce unique text, but that's only necessary if we can drop the cache (later)
        private const val COLUMN_IMAGE_URI = "IMAGE_URI"
        private const val COLUMN_FOLDER_ID = "FOLDER_ID"
        const val FOLDERS_TABLE = "CLIPBOARD_FOLDERS"
        private const val FOLDER_COLUMN_NAME = "NAME"
        private const val FOLDER_COLUMN_CREATED = "CREATED"
        const val CREATE_TABLE = """
            CREATE TABLE $TABLE (
                $COLUMN_ID INTEGER PRIMARY KEY,
                $COLUMN_TIMESTAMP INTEGER NOT NULL,
                $COLUMN_PINNED TINYINT NOT NULL,
                $COLUMN_TEXT TEXT,
                $COLUMN_IMAGE_URI TEXT,
                $COLUMN_FOLDER_ID INTEGER
            )
        """
        const val CREATE_FOLDERS_TABLE =
            "CREATE TABLE IF NOT EXISTS $FOLDERS_TABLE (" +
                "$COLUMN_ID INTEGER PRIMARY KEY, " +
                "$FOLDER_COLUMN_NAME TEXT NOT NULL COLLATE NOCASE UNIQUE, " +
                "$FOLDER_COLUMN_CREATED INTEGER NOT NULL DEFAULT 0)"
        const val CREATE_FOLDER_INDEX =
            "CREATE INDEX IF NOT EXISTS IDX_CLIPBOARD_FOLDER ON $TABLE($COLUMN_FOLDER_ID)"

        private var instance: ClipboardDao? = null

        /** Returns the instance or creates a new one. Returns null if instance can't be created (e.g. no access to db due to device being locked) */
        @Synchronized
        fun getInstance(context: Context): ClipboardDao? {
            if (instance == null)
                try {
                    instance = ClipboardDao(Database.getInstance(context))
                } catch (e: Throwable) {
                    Log.e(TAG, "can't create ClipboardDao", e)
                }
            return instance
        }

        @Synchronized
        fun closeInstance() {
            instance?.let {
                synchronized(it) { // let a running read or write finish first
                    it.isClosed = true
                    it.db.close()
                }
            }
            instance = null
        }
    }
}
