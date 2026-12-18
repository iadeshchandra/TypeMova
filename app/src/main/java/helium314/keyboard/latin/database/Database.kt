// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.typemova.keyboard.clipboard.FolderMigration
import helium314.keyboard.latin.utils.Log
import java.io.File

class Database private constructor(context: Context, name: String = NAME) : SQLiteOpenHelper(context, name, null, VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(ClipboardDao.CREATE_TABLE)
        db.execSQL(ClipboardDao.CREATE_FOLDERS_TABLE)
        db.execSQL(ClipboardDao.CREATE_FOLDER_INDEX)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // TypeMova Phase 3.5: additive-only migration (new table + nullable
        // column + index), planned by the pure FolderMigration so the exact
        // statements are unit-tested. SQLiteOpenHelper runs this in a
        // transaction: either every statement lands or the old DB stays.
        // No clip row is rewritten or deleted; existing clips read as
        // unfiled (FOLDER_ID null).
        val columns = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info(CLIPBOARD)", null).use {
            while (it.moveToNext()) it.getString(1)?.let { name -> columns.add(name) }
        }
        val tables = mutableSetOf<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use {
            while (it.moveToNext()) it.getString(0)?.let { name -> tables.add(name) }
        }
        FolderMigration.upgradeStatements(oldVersion, columns, tables).forEach { db.execSQL(it) }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // TypeMova Phase 3.5: keep the v3 schema. Older builds query explicit
        // columns and ignore CLIPBOARD_FOLDERS / FOLDER_ID, so an older APK
        // can open this database without losing clips or folder labels
        // (instead of SQLiteOpenHelper's default crash). The helper then
        // records the lower version; re-upgrading re-runs the idempotent
        // statements above harmlessly.
    }

    companion object {
        private val TAG = Database::class.java.simpleName
        private const val VERSION = 3 // TypeMova Phase 3.5: clipboard folders
        const val NAME = "leantype.db"
        private var instance: Database? = null
        fun getInstance(context: Context): Database {
            return instance ?: Database(context).also { instance = it }
        }

        // needs to be in sync with db version
        fun copyFromDb(file: File, context: Context) {
            if (!file.exists())
                return
            val otherDb = Database(context, file.name)
            val clipDao = ClipboardDao.getInstance(context) // insert to dao because of cache
            if (clipDao == null) {
                Log.e(TAG, "can't transfer clipboard data because ClipboardDao is null")
                return
            }
            val otherColumns = mutableSetOf<String>()
            otherDb.readableDatabase.rawQuery("PRAGMA table_info(CLIPBOARD)", null).use {
                while (it.moveToNext()) it.getString(1)?.let { name -> otherColumns.add(name) }
            }
            val hasImageUri = "IMAGE_URI" in otherColumns
            val hasFolderId = "FOLDER_ID" in otherColumns
            // TypeMova Phase 3.5: recreate backup folders first, mapping old
            // folder ids to the ids in this database (same name reuses the
            // existing folder). Backups without folders restore as before.
            val folderIdMap = mutableMapOf<Long, Long>()
            if (hasFolderId) {
                try {
                    otherDb.readableDatabase.rawQuery(
                        "SELECT ID, NAME FROM ${ClipboardDao.FOLDERS_TABLE}", null
                    ).use {
                        while (it.moveToNext()) {
                            val created = clipDao.createFolder(it.getString(1) ?: "")
                            if (created != null) folderIdMap[it.getLong(0)] = created.id
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "backup has no readable folders table: ${e.message}")
                }
            }
            val columns = mutableListOf("TIMESTAMP", "PINNED", "TEXT")
            if (hasImageUri) columns.add("IMAGE_URI")
            if (hasFolderId) columns.add("FOLDER_ID")
            val query = "SELECT ${columns.joinToString(", ")} FROM CLIPBOARD"
            otherDb.readableDatabase.rawQuery(query, null)
                .use {
                    clipDao.clear()
                    while (it.moveToNext()) {
                        var index = 3
                        val imageUri = if (hasImageUri) {
                            val value = if (it.isNull(index)) null else it.getString(index)
                            index++
                            value
                        } else null
                        val oldFolderId = if (hasFolderId && !it.isNull(index)) it.getLong(index) else null
                        val text = it.getString(2) ?: ""
                        clipDao.addClip(it.getLong(0), it.getInt(1) != 0, text, imageUri)
                        val newFolderId = oldFolderId?.let { id -> folderIdMap[id] }
                        if (newFolderId != null) {
                            clipDao.getClips().firstOrNull { clip ->
                                clip.text == text && clip.imageUri == imageUri
                            }?.let { clip -> clipDao.setClipFolder(clip.id, newFolderId) }
                        }
                    }
                }
            otherDb.close()
            file.delete()
        }

        @Synchronized
        fun closeInstance() {
            instance?.close()
            instance = null
        }
    }
}
