// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

/**
 * Clipboard folders core (Phase 3.5). Pure Kotlin, no Android imports, so it
 * is unit-testable off-device. The Android layer (DAO/UI) owns persistence and
 * rendering; everything decidable without Android lives here.
 *
 * Selection model: the folder picker is a single [Long] selection.
 *  - [FolderPolicy.SELECTION_ALL] (0): every clip.
 *  - [FolderPolicy.SELECTION_PINNED] (-1): pinned clips, filed or not.
 *  - [FolderPolicy.SELECTION_UNFILED] (-2): clips with no folder.
 *  - any positive value: the folder with that id (folder ids are SQLite
 *    rowids, always positive).
 *  - any other negative value: invalid, matches nothing (fail closed rather
 *    than silently showing everything).
 *
 * Deleting a folder never deletes clips: the storage layer nulls their
 * FOLDER_ID (they become unfiled) and the UI falls back via
 * [FolderPolicy.afterFolderDeleted].
 */
data class ClipFolder(val id: Long, val name: String)

object FolderPolicy {

    const val SELECTION_ALL: Long = 0L
    const val SELECTION_PINNED: Long = -1L
    const val SELECTION_UNFILED: Long = -2L

    /** Folder names are capped at this many characters after normalising. */
    const val MAX_NAME_LENGTH: Int = 40

    private val WHITESPACE_RUN = Regex("\\s+")

    /**
     * Normalises a raw folder name, or returns null when there is no usable
     * name: trims, collapses every inner whitespace run (spaces, tabs,
     * newlines) to a single space, rejects blank, and caps the result at
     * [MAX_NAME_LENGTH] characters (truncating, then trimming any trailing
     * space the cut exposed). Truncation rather than rejection: a long pasted
     * name still yields a folder instead of a dead-end error.
     */
    fun normalizeName(raw: String): String? {
        // Bound the regex input; the stored name is capped at 40 chars anyway.
        val collapsed = raw.trim().take(1024).replace(WHITESPACE_RUN, " ").trim()
        if (collapsed.isEmpty()) return null
        if (collapsed.length <= MAX_NAME_LENGTH) return collapsed
        return collapsed.take(MAX_NAME_LENGTH).trimEnd().ifEmpty { null }
    }

    /**
     * True when [name] (normalised here, so callers may pass raw input)
     * collides case-insensitively with an existing folder. [excludeId] is the
     * folder being renamed, so keeping its own name (any case/spacing) is not
     * a duplicate. A blank/invalid [name] is not a duplicate — it is invalid,
     * which [normalizeName] / [validatedRename] report separately.
     * Mirrors the DB constraint `NAME ... COLLATE NOCASE UNIQUE`.
     */
    fun isDuplicate(name: String, existing: List<ClipFolder>, excludeId: Long? = null): Boolean {
        val normalized = normalizeName(name) ?: return false
        return existing.any { folder ->
            folder.id != excludeId &&
                normalizeName(folder.name)?.equals(normalized, ignoreCase = true) == true
        }
    }

    /**
     * Rename/create validation in one call: the normalised name to store, or
     * null when the raw input is blank or duplicates another folder. Pass
     * [excludeId] = the folder being renamed, or null when creating.
     */
    fun validatedRename(raw: String, existing: List<ClipFolder>, excludeId: Long? = null): String? {
        val normalized = normalizeName(raw) ?: return null
        return if (isDuplicate(normalized, existing, excludeId)) null else normalized
    }

    /** Whether a clip belongs in the current picker [selection]. See class doc. */
    fun matchesSelection(selection: Long, clipFolderId: Long?, isPinned: Boolean): Boolean =
        when {
            selection == SELECTION_ALL -> true
            selection == SELECTION_PINNED -> isPinned
            selection == SELECTION_UNFILED -> clipFolderId == null
            selection > 0L -> clipFolderId == selection
            else -> false // unknown negative selection: match nothing
        }

    /**
     * Selection to show after folder [deletedId] is deleted: [SELECTION_ALL]
     * when the deleted folder was selected, otherwise [selection] unchanged.
     * Non-positive [deletedId] is not a folder, so it never resets selection.
     */
    fun afterFolderDeleted(selection: Long, deletedId: Long): Long =
        if (deletedId > 0L && selection == deletedId) SELECTION_ALL else selection
}

/**
 * Database migration to schema v3 (folders), as pure statement generation.
 *
 * The Android layer snapshots the current schema (column names of CLIPBOARD,
 * table names in the database — e.g. via PRAGMA table_info / sqlite_master),
 * asks for the statements, and executes them in order. Statements are
 * idempotent for a given snapshot: re-asking with the post-migration schema
 * yields only `IF NOT EXISTS`-guarded statements (or none), never a repeated
 * `ADD COLUMN`. ALTERs are emitted only when the column is actually missing,
 * so a partially migrated database heals instead of crashing.
 *
 * Safety: this migration only ever ADDs columns/tables/indexes. It never
 * DROPs or DELETEs, so no clip or folder data can be lost by upgrading, and
 * a downgrade (oldVersion >= [DB_VERSION], or extra unknown columns from a
 * newer build) is a no-op — extra columns are simply ignored.
 *
 * Note on the folders table: `NAME TEXT NOT NULL COLLATE NOCASE UNIQUE`.
 * SQLite accepts column constraints in any order (both `UNIQUE COLLATE
 * NOCASE` and `COLLATE NOCASE UNIQUE` create and enforce case-insensitive
 * uniqueness — verified against sqlite3), but COLLATE-then-UNIQUE is the
 * canonical documented order, so that is what is emitted.
 */
object FolderMigration {

    const val DB_VERSION: Int = 3

    const val ADD_IMAGE_URI: String =
        "ALTER TABLE CLIPBOARD ADD COLUMN IMAGE_URI TEXT"
    const val CREATE_FOLDERS_TABLE: String =
        "CREATE TABLE IF NOT EXISTS CLIPBOARD_FOLDERS (" +
            "ID INTEGER PRIMARY KEY, " +
            "NAME TEXT NOT NULL COLLATE NOCASE UNIQUE, " +
            "CREATED INTEGER NOT NULL DEFAULT 0)"
    const val ADD_FOLDER_ID: String =
        "ALTER TABLE CLIPBOARD ADD COLUMN FOLDER_ID INTEGER"
    const val CREATE_FOLDER_INDEX: String =
        "CREATE INDEX IF NOT EXISTS IDX_CLIPBOARD_FOLDER ON CLIPBOARD(FOLDER_ID)"

    /**
     * Statements to bring a database at [oldVersion] up to [DB_VERSION].
     * [existingColumns] = column names currently on CLIPBOARD,
     * [existingTables] = table names currently in the database; both are
     * matched case-insensitively. Empty when already current or newer.
     */
    fun upgradeStatements(
        oldVersion: Int,
        existingColumns: Set<String>,
        existingTables: Set<String>
    ): List<String> {
        if (oldVersion >= DB_VERSION) return emptyList()
        val columns = existingColumns.mapTo(HashSet()) { it.uppercase() }
        val tables = existingTables.mapTo(HashSet()) { it.uppercase() }
        val statements = mutableListOf<String>()
        // v1 -> v2 (pre-existing step, kept here so one call covers v1 -> v3).
        if (oldVersion < 2 && "IMAGE_URI" !in columns) {
            statements += ADD_IMAGE_URI
        }
        // v2 -> v3: folders.
        if ("CLIPBOARD_FOLDERS" !in tables) {
            statements += CREATE_FOLDERS_TABLE
        }
        if ("FOLDER_ID" !in columns) {
            statements += ADD_FOLDER_ID
        }
        statements += CREATE_FOLDER_INDEX
        return statements
    }
}
