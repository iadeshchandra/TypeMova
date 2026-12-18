// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 3.5 acceptance for clipboard folders + configurable OTP expiry.
 * Cases mirror the Python executable spec in docs/clipboard/tests/
 * (folders_mirror.py / run_folders_tests.py) — keep them in lock-step.
 * The Python runner additionally executes the migration statements against
 * a real sqlite3 database; here the statement lists themselves are pinned.
 */
class ClipFoldersTest {

    private val folders = listOf(
        ClipFolder(1L, "Work"),
        ClipFolder(2L, "Family Photos"),
        ClipFolder(3L, "bank")
    )

    // ---- normalizeName ----
    @Test fun normalizeTrimsAndCollapses() {
        assertEquals("Work", FolderPolicy.normalizeName("  Work  "))
        assertEquals("Family Photos", FolderPolicy.normalizeName("Family   Photos"))
        assertEquals("a b c", FolderPolicy.normalizeName("a\tb\nc"))
        assertEquals("Work", FolderPolicy.normalizeName("Work"))
    }

    @Test fun normalizeRejectsBlank() {
        assertNull(FolderPolicy.normalizeName(""))
        assertNull(FolderPolicy.normalizeName("   "))
        assertNull(FolderPolicy.normalizeName("\t\n "))
    }

    @Test fun normalizeCapsAt40() {
        assertEquals(40, FolderPolicy.MAX_NAME_LENGTH)
        assertEquals("a".repeat(40), FolderPolicy.normalizeName("a".repeat(40)))
        assertEquals("a".repeat(40), FolderPolicy.normalizeName("a".repeat(55)))
        // Cut landing on a space: trailing space trimmed, 39 chars remain.
        assertEquals("a".repeat(39), FolderPolicy.normalizeName("a".repeat(39) + " bbbb"))
        // Collapse happens before the cap.
        assertEquals("a b", FolderPolicy.normalizeName("a" + " ".repeat(50) + "b"))
    }

    // ---- isDuplicate / validatedRename ----
    @Test fun duplicateIsCaseAndSpacingInsensitive() {
        assertTrue(FolderPolicy.isDuplicate("work", folders))
        assertTrue(FolderPolicy.isDuplicate("  WORK ", folders))
        assertTrue(FolderPolicy.isDuplicate("family    photos", folders))
        assertTrue(FolderPolicy.isDuplicate("BANK", folders))
        assertFalse(FolderPolicy.isDuplicate("Travel", folders))
        assertFalse(FolderPolicy.isDuplicate("Work stuff", folders))
        assertFalse(FolderPolicy.isDuplicate("Work", emptyList()))
    }

    @Test fun duplicateExcludeIdAllowsOwnName() {
        assertFalse(FolderPolicy.isDuplicate("work", folders, excludeId = 1L))
        assertFalse(FolderPolicy.isDuplicate("Work", folders, excludeId = 1L))
        assertTrue(FolderPolicy.isDuplicate("bank", folders, excludeId = 1L))
        // Blank is invalid, not a duplicate.
        assertFalse(FolderPolicy.isDuplicate("   ", folders))
    }

    @Test fun validatedRename() {
        assertEquals("Travel", FolderPolicy.validatedRename("  Travel ", folders))
        assertEquals("Work", FolderPolicy.validatedRename(" Work", folders, excludeId = 1L))
        assertNull(FolderPolicy.validatedRename("work", folders))
        assertNull(FolderPolicy.validatedRename("bank", folders, excludeId = 1L))
        assertNull(FolderPolicy.validatedRename("   ", folders))
        assertNull(FolderPolicy.validatedRename("", folders, excludeId = 1L))
    }

    // ---- matchesSelection ----
    @Test fun selectionConstants() {
        assertEquals(0L, FolderPolicy.SELECTION_ALL)
        assertEquals(-1L, FolderPolicy.SELECTION_PINNED)
        assertEquals(-2L, FolderPolicy.SELECTION_UNFILED)
    }

    @Test fun matchesAllPinnedUnfiled() {
        assertTrue(FolderPolicy.matchesSelection(FolderPolicy.SELECTION_ALL, null, false))
        assertTrue(FolderPolicy.matchesSelection(FolderPolicy.SELECTION_ALL, 1L, true))
        assertTrue(FolderPolicy.matchesSelection(FolderPolicy.SELECTION_PINNED, null, true))
        assertTrue(FolderPolicy.matchesSelection(FolderPolicy.SELECTION_PINNED, 1L, true))
        assertFalse(FolderPolicy.matchesSelection(FolderPolicy.SELECTION_PINNED, 1L, false))
        assertTrue(FolderPolicy.matchesSelection(FolderPolicy.SELECTION_UNFILED, null, false))
        assertTrue(FolderPolicy.matchesSelection(FolderPolicy.SELECTION_UNFILED, null, true))
        assertFalse(FolderPolicy.matchesSelection(FolderPolicy.SELECTION_UNFILED, 1L, false))
    }

    @Test fun matchesFolderAndInvalidSelection() {
        assertTrue(FolderPolicy.matchesSelection(1L, 1L, false))
        assertTrue(FolderPolicy.matchesSelection(1L, 1L, true))
        assertFalse(FolderPolicy.matchesSelection(1L, 2L, false))
        assertFalse(FolderPolicy.matchesSelection(1L, null, false))
        // Unknown negative selections fail closed.
        assertFalse(FolderPolicy.matchesSelection(-3L, null, true))
        assertFalse(FolderPolicy.matchesSelection(-99L, 1L, true))
    }

    // ---- afterFolderDeleted ----
    @Test fun afterFolderDeletedFallsBackOnlyWhenSelected() {
        assertEquals(FolderPolicy.SELECTION_ALL, FolderPolicy.afterFolderDeleted(1L, 1L))
        assertEquals(2L, FolderPolicy.afterFolderDeleted(2L, 1L))
        assertEquals(
            FolderPolicy.SELECTION_PINNED,
            FolderPolicy.afterFolderDeleted(FolderPolicy.SELECTION_PINNED, 1L)
        )
        assertEquals(
            FolderPolicy.SELECTION_UNFILED,
            FolderPolicy.afterFolderDeleted(FolderPolicy.SELECTION_UNFILED, 1L)
        )
        assertEquals(FolderPolicy.SELECTION_ALL, FolderPolicy.afterFolderDeleted(0L, 1L))
        // Non-folder ids never reset the selection.
        assertEquals(-1L, FolderPolicy.afterFolderDeleted(-1L, -1L))
        assertEquals(1L, FolderPolicy.afterFolderDeleted(1L, 0L))
    }

    // ---- FolderMigration statement generation ----
    private val v1Columns = setOf("ID", "TIMESTAMP", "PINNED", "TEXT")
    private val v2Columns = v1Columns + "IMAGE_URI"
    private val v3Columns = v2Columns + "FOLDER_ID"
    private val baseTables = setOf("CLIPBOARD")
    private val v3Tables = setOf("CLIPBOARD", "CLIPBOARD_FOLDERS")

    @Test fun migrationDbVersion() {
        assertEquals(3, FolderMigration.DB_VERSION)
    }

    @Test fun migrationV1ToV3() {
        assertEquals(
            listOf(
                "ALTER TABLE CLIPBOARD ADD COLUMN IMAGE_URI TEXT",
                "CREATE TABLE IF NOT EXISTS CLIPBOARD_FOLDERS (" +
                    "ID INTEGER PRIMARY KEY, " +
                    "NAME TEXT NOT NULL COLLATE NOCASE UNIQUE, " +
                    "CREATED INTEGER NOT NULL DEFAULT 0)",
                "ALTER TABLE CLIPBOARD ADD COLUMN FOLDER_ID INTEGER",
                "CREATE INDEX IF NOT EXISTS IDX_CLIPBOARD_FOLDER ON CLIPBOARD(FOLDER_ID)"
            ),
            FolderMigration.upgradeStatements(1, v1Columns, baseTables)
        )
    }

    @Test fun migrationV2ToV3() {
        val statements = FolderMigration.upgradeStatements(2, v2Columns, baseTables)
        assertEquals(
            listOf(
                FolderMigration.CREATE_FOLDERS_TABLE,
                FolderMigration.ADD_FOLDER_ID,
                FolderMigration.CREATE_FOLDER_INDEX
            ),
            statements
        )
        assertFalse(statements.any { it.contains("IMAGE_URI") })
    }

    @Test fun migrationFreshV3ShapeNeedsOnlyTableAndIndex() {
        // Fresh install already has FOLDER_ID/IMAGE_URI columns; only the
        // folders table + index remain, both IF NOT EXISTS-guarded.
        assertEquals(
            listOf(FolderMigration.CREATE_FOLDERS_TABLE, FolderMigration.CREATE_FOLDER_INDEX),
            FolderMigration.upgradeStatements(2, v3Columns, baseTables)
        )
        // Fully migrated schema re-asked at an old version: index only.
        assertEquals(
            listOf(FolderMigration.CREATE_FOLDER_INDEX),
            FolderMigration.upgradeStatements(1, v3Columns, v3Tables)
        )
    }

    @Test fun migrationCurrentOrNewerIsNoOp() {
        assertTrue(FolderMigration.upgradeStatements(3, v3Columns, v3Tables).isEmpty())
        // Downgrade / future build: extra unknown columns are ignored.
        assertTrue(
            FolderMigration.upgradeStatements(4, v3Columns + "FUTURE_COL", v3Tables).isEmpty()
        )
        assertTrue(FolderMigration.upgradeStatements(3, v1Columns, baseTables).isEmpty())
    }

    @Test fun migrationPartialAndCaseInsensitiveInputs() {
        // IMAGE_URI already added but version still 1 (partial migration):
        // no repeated ADD COLUMN.
        assertFalse(
            FolderMigration.upgradeStatements(1, v2Columns, baseTables)
                .any { it.contains("IMAGE_URI") }
        )
        // Folders table already exists: CREATE skipped, rest still emitted.
        assertEquals(
            listOf(FolderMigration.ADD_FOLDER_ID, FolderMigration.CREATE_FOLDER_INDEX),
            FolderMigration.upgradeStatements(2, v2Columns, v3Tables)
        )
        // Schema snapshot matching is case-insensitive.
        assertEquals(
            listOf(FolderMigration.CREATE_FOLDER_INDEX),
            FolderMigration.upgradeStatements(
                1,
                setOf("id", "timestamp", "pinned", "text", "image_uri", "folder_id"),
                setOf("clipboard", "clipboard_folders")
            )
        )
    }

    @Test fun migrationNeverDropsOrDeletes() {
        for (oldVersion in 0..5) {
            for (columns in listOf(v1Columns, v2Columns, v3Columns)) {
                for (tables in listOf(baseTables, v3Tables)) {
                    val statements = FolderMigration.upgradeStatements(oldVersion, columns, tables)
                    assertFalse(
                        statements.any {
                            val sql = it.uppercase()
                            sql.contains("DROP") || sql.contains("DELETE")
                        }
                    )
                }
            }
        }
    }

    @Test fun migrationCollateOrderIsCanonical() {
        assertTrue(FolderMigration.CREATE_FOLDERS_TABLE.contains("COLLATE NOCASE UNIQUE"))
        assertFalse(FolderMigration.CREATE_FOLDERS_TABLE.contains("UNIQUE COLLATE"))
    }

    // ---- Configurable OTP expiry ----
    @Test fun otpExpiryChoicesAndSanitize() {
        assertEquals(listOf(1, 5, 15), SmartClipPolicy.OTP_EXPIRY_CHOICES_MINUTES)
        assertEquals(5, SmartClipPolicy.DEFAULT_OTP_EXPIRY_MINUTES)
        assertEquals(1, SmartClipPolicy.sanitizeOtpExpiryMinutes(1))
        assertEquals(5, SmartClipPolicy.sanitizeOtpExpiryMinutes(5))
        assertEquals(15, SmartClipPolicy.sanitizeOtpExpiryMinutes(15))
        // Exact-match only: near values fall back to the default, never round.
        assertEquals(5, SmartClipPolicy.sanitizeOtpExpiryMinutes(2))
        assertEquals(5, SmartClipPolicy.sanitizeOtpExpiryMinutes(14))
        assertEquals(5, SmartClipPolicy.sanitizeOtpExpiryMinutes(16))
        assertEquals(5, SmartClipPolicy.sanitizeOtpExpiryMinutes(0))
        assertEquals(5, SmartClipPolicy.sanitizeOtpExpiryMinutes(-1))
        assertEquals(5, SmartClipPolicy.sanitizeOtpExpiryMinutes(60))
    }

    @Test fun otpExpiryMillisConversion() {
        assertEquals(60_000L, SmartClipPolicy.otpExpiryMillis(1))
        assertEquals(300_000L, SmartClipPolicy.otpExpiryMillis(5))
        assertEquals(900_000L, SmartClipPolicy.otpExpiryMillis(15))
        assertEquals(300_000L, SmartClipPolicy.otpExpiryMillis(7)) // sanitised
        assertEquals(SmartClipPolicy.OTP_EXPIRY_MILLIS, SmartClipPolicy.otpExpiryMillis(5))
    }

    @Test fun expiresAtWithConfiguredOtpExpiry() {
        val t = 1_000_000L
        val oneMinute = SmartClipPolicy.otpExpiryMillis(1)
        val fifteenMinutes = SmartClipPolicy.otpExpiryMillis(15)
        assertEquals(
            t + 60_000L,
            SmartClipPolicy.expiresAt(ClipType.OTP, false, t, pinned = true, oneMinute)
        )
        assertEquals(
            t + 900_000L,
            SmartClipPolicy.expiresAt(ClipType.OTP, false, t, pinned = false, fifteenMinutes)
        )
        // Sensitive expiry ignores the OTP setting: fixed 5 minutes.
        assertEquals(
            t + 300_000L,
            SmartClipPolicy.expiresAt(ClipType.TEXT, true, t, pinned = true, fifteenMinutes)
        )
        assertEquals(
            t + 300_000L,
            SmartClipPolicy.expiresAt(ClipType.TEXT, true, t, pinned = false, oneMinute)
        )
        // Ordinary clips unaffected.
        assertNull(SmartClipPolicy.expiresAt(ClipType.TEXT, false, t, pinned = true, oneMinute))
        assertNull(SmartClipPolicy.expiresAt(ClipType.LINK, false, t, pinned = false, oneMinute))
        // Zero lifetime expires immediately (fail-safe).
        assertEquals(t, SmartClipPolicy.expiresAt(ClipType.OTP, false, t, pinned = false, 0L))
    }

    @Test fun isExpiredWithConfiguredOtpExpiry() {
        val t = 1_000_000L
        val oneMinute = SmartClipPolicy.otpExpiryMillis(1)
        assertFalse(
            SmartClipPolicy.isExpired(ClipType.OTP, false, t, pinned = true, now = t + 59_999L, oneMinute)
        )
        assertTrue(
            SmartClipPolicy.isExpired(ClipType.OTP, false, t, pinned = true, now = t + 60_000L, oneMinute)
        )
        // Still alive at 5 minutes under a 15-minute setting...
        val fifteenMinutes = SmartClipPolicy.otpExpiryMillis(15)
        assertFalse(
            SmartClipPolicy.isExpired(
                ClipType.OTP, false, t, pinned = false, now = t + 300_000L, fifteenMinutes
            )
        )
        // ...but a sensitive clip is dead at 5 minutes regardless.
        assertTrue(
            SmartClipPolicy.isExpired(
                ClipType.TEXT, true, t, pinned = true, now = t + 300_000L, fifteenMinutes
            )
        )
    }

    @Test fun defaultSignaturesUnchanged() {
        // Pre-Phase-3.5 callers keep the 5-minute behaviour exactly.
        val t = 1_000_000L
        assertEquals(t + 300_000L, SmartClipPolicy.expiresAt(ClipType.OTP, false, t, pinned = true))
        assertTrue(SmartClipPolicy.isExpired(ClipType.OTP, false, t, pinned = true, now = t + 300_000L))
        assertFalse(
            SmartClipPolicy.isExpired(ClipType.OTP, false, t, pinned = false, now = t + 299_999L)
        )
    }
}
