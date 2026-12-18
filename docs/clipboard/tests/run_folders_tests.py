# SPDX-License-Identifier: GPL-3.0-only
"""Runs the Phase 3.5 folders mirror cases (lock-step with ClipFoldersTest.kt).

Beyond the policy checks, the migration statements are executed against real
sqlite3 databases shaped like schema v1 / v2 / fresh-v3, including a
downgrade-with-extra-column case and the folder-delete fallback mapping.
"""
import os
import sqlite3
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from folders_mirror import (  # noqa: E402
    ADD_FOLDER_ID, ADD_IMAGE_URI, CREATE_FOLDER_INDEX, CREATE_FOLDERS_TABLE,
    DB_VERSION, MAX_NAME_LENGTH, OTP_EXPIRY_CHOICES_MINUTES, SELECTION_ALL,
    SELECTION_PINNED, SELECTION_UNFILED, ClipFolder, after_folder_deleted,
    expires_at, is_duplicate, is_expired, matches_selection, normalize_name,
    otp_expiry_millis, sanitize_otp_expiry_minutes, upgrade_statements,
    validated_rename,
)

passed = failed = 0


def check(name, actual, expected):
    global passed, failed
    if actual == expected:
        passed += 1
    else:
        failed += 1
        print(f"FAIL {name}: expected {expected!r}, got {actual!r}")


folders = [ClipFolder(1, "Work"), ClipFolder(2, "Family Photos"), ClipFolder(3, "bank")]

# normalize_name
check("norm-trim", normalize_name("  Work  "), "Work")
check("norm-collapse", normalize_name("Family   Photos"), "Family Photos")
check("norm-tabs", normalize_name("a\tb\nc"), "a b c")
check("norm-plain", normalize_name("Work"), "Work")
check("norm-empty", normalize_name(""), None)
check("norm-blank", normalize_name("   "), None)
check("norm-blank-ws", normalize_name("\t\n "), None)
check("norm-max", MAX_NAME_LENGTH, 40)
check("norm-40", normalize_name("a" * 40), "a" * 40)
check("norm-cap", normalize_name("a" * 55), "a" * 40)
check("norm-cap-space", normalize_name("a" * 39 + " bbbb"), "a" * 39)
check("norm-collapse-before-cap", normalize_name("a" + " " * 50 + "b"), "a b")

# is_duplicate / validated_rename
check("dup-lower", is_duplicate("work", folders), True)
check("dup-upper-spaced", is_duplicate("  WORK ", folders), True)
check("dup-spacing", is_duplicate("family    photos", folders), True)
check("dup-bank", is_duplicate("BANK", folders), True)
check("dup-new", is_duplicate("Travel", folders), False)
check("dup-prefix", is_duplicate("Work stuff", folders), False)
check("dup-empty", is_duplicate("Work", []), False)
check("dup-exclude-own", is_duplicate("work", folders, exclude_id=1), False)
check("dup-exclude-other", is_duplicate("bank", folders, exclude_id=1), True)
check("dup-blank", is_duplicate("   ", folders), False)
check("rename-ok", validated_rename("  Travel ", folders), "Travel")
check("rename-own", validated_rename(" Work", folders, exclude_id=1), "Work")
check("rename-dup", validated_rename("work", folders), None)
check("rename-dup-other", validated_rename("bank", folders, exclude_id=1), None)
check("rename-blank", validated_rename("   ", folders), None)
check("rename-empty", validated_rename("", folders, exclude_id=1), None)

# matches_selection
check("sel-consts", (SELECTION_ALL, SELECTION_PINNED, SELECTION_UNFILED), (0, -1, -2))
check("sel-all-unfiled", matches_selection(SELECTION_ALL, None, False), True)
check("sel-all-filed-pinned", matches_selection(SELECTION_ALL, 1, True), True)
check("sel-pinned-unfiled", matches_selection(SELECTION_PINNED, None, True), True)
check("sel-pinned-filed", matches_selection(SELECTION_PINNED, 1, True), True)
check("sel-pinned-no", matches_selection(SELECTION_PINNED, 1, False), False)
check("sel-unfiled", matches_selection(SELECTION_UNFILED, None, False), True)
check("sel-unfiled-pinned", matches_selection(SELECTION_UNFILED, None, True), True)
check("sel-unfiled-no", matches_selection(SELECTION_UNFILED, 1, False), False)
check("sel-folder", matches_selection(1, 1, False), True)
check("sel-folder-pinned", matches_selection(1, 1, True), True)
check("sel-folder-other", matches_selection(1, 2, False), False)
check("sel-folder-unfiled", matches_selection(1, None, False), False)
check("sel-invalid-neg", matches_selection(-3, None, True), False)
check("sel-invalid-neg2", matches_selection(-99, 1, True), False)

# after_folder_deleted
check("del-selected", after_folder_deleted(1, 1), SELECTION_ALL)
check("del-other", after_folder_deleted(2, 1), 2)
check("del-pinned-sel", after_folder_deleted(SELECTION_PINNED, 1), SELECTION_PINNED)
check("del-unfiled-sel", after_folder_deleted(SELECTION_UNFILED, 1), SELECTION_UNFILED)
check("del-all-sel", after_folder_deleted(0, 1), SELECTION_ALL)
check("del-nonfolder", after_folder_deleted(-1, -1), -1)
check("del-zero", after_folder_deleted(1, 0), 1)

# OTP expiry policy
check("otp-choices", OTP_EXPIRY_CHOICES_MINUTES, [1, 5, 15])
for value, expected in [(1, 1), (5, 5), (15, 15), (2, 5), (14, 5), (16, 5),
                        (0, 5), (-1, 5), (60, 5)]:
    check(f"otp-sanitize-{value}", sanitize_otp_expiry_minutes(value), expected)
check("otp-millis-1", otp_expiry_millis(1), 60_000)
check("otp-millis-5", otp_expiry_millis(5), 300_000)
check("otp-millis-15", otp_expiry_millis(15), 900_000)
check("otp-millis-sanitised", otp_expiry_millis(7), 300_000)
t = 1_000_000
check("expiry-otp-1m", expires_at("OTP", False, t, True, otp_expiry_millis(1)), t + 60_000)
check("expiry-otp-15m", expires_at("OTP", False, t, False, otp_expiry_millis(15)), t + 900_000)
check("expiry-sensitive-fixed-15", expires_at("TEXT", True, t, True, otp_expiry_millis(15)), t + 300_000)
check("expiry-sensitive-fixed-1", expires_at("TEXT", True, t, False, otp_expiry_millis(1)), t + 300_000)
check("expiry-ordinary-pinned", expires_at("TEXT", False, t, True, otp_expiry_millis(1)), None)
check("expiry-ordinary-link", expires_at("LINK", False, t, False, otp_expiry_millis(1)), None)
check("expiry-otp-zero", expires_at("OTP", False, t, False, 0), t)
check("expiry-default", expires_at("OTP", False, t, True), t + 300_000)
check("expired-1m-before", is_expired("OTP", False, t, True, t + 59_999, otp_expiry_millis(1)), False)
check("expired-1m-at", is_expired("OTP", False, t, True, t + 60_000, otp_expiry_millis(1)), True)
check("expired-15m-at-5", is_expired("OTP", False, t, False, t + 300_000, otp_expiry_millis(15)), False)
check("expired-sensitive-at-5", is_expired("TEXT", True, t, True, t + 300_000, otp_expiry_millis(15)), True)
check("expired-default-at", is_expired("OTP", False, t, True, t + 300_000), True)
check("expired-default-before", is_expired("OTP", False, t, False, t + 299_999), False)

# Migration statement generation (contents pinned, as in ClipFoldersTest.kt)
V1_COLS = {"ID", "TIMESTAMP", "PINNED", "TEXT"}
V2_COLS = V1_COLS | {"IMAGE_URI"}
V3_COLS = V2_COLS | {"FOLDER_ID"}
BASE_TABLES = {"CLIPBOARD"}
V3_TABLES = {"CLIPBOARD", "CLIPBOARD_FOLDERS"}

check("mig-version", DB_VERSION, 3)
check("mig-v1-stmts", upgrade_statements(1, V1_COLS, BASE_TABLES),
      [ADD_IMAGE_URI, CREATE_FOLDERS_TABLE, ADD_FOLDER_ID, CREATE_FOLDER_INDEX])
check("mig-v1-literal", upgrade_statements(1, V1_COLS, BASE_TABLES)[1],
      "CREATE TABLE IF NOT EXISTS CLIPBOARD_FOLDERS (ID INTEGER PRIMARY KEY, "
      "NAME TEXT NOT NULL COLLATE NOCASE UNIQUE, CREATED INTEGER NOT NULL DEFAULT 0)")
check("mig-v2-stmts", upgrade_statements(2, V2_COLS, BASE_TABLES),
      [CREATE_FOLDERS_TABLE, ADD_FOLDER_ID, CREATE_FOLDER_INDEX])
check("mig-fresh-v3-shape", upgrade_statements(2, V3_COLS, BASE_TABLES),
      [CREATE_FOLDERS_TABLE, CREATE_FOLDER_INDEX])
check("mig-remigrated", upgrade_statements(1, V3_COLS, V3_TABLES), [CREATE_FOLDER_INDEX])
check("mig-current-noop", upgrade_statements(3, V3_COLS, V3_TABLES), [])
check("mig-downgrade-noop", upgrade_statements(4, V3_COLS | {"FUTURE_COL"}, V3_TABLES), [])
check("mig-v3-oldshape-noop", upgrade_statements(3, V1_COLS, BASE_TABLES), [])
check("mig-partial-image", "IMAGE_URI" in " ".join(upgrade_statements(1, V2_COLS, BASE_TABLES)), False)
check("mig-folders-exist", upgrade_statements(2, V2_COLS, V3_TABLES),
      [ADD_FOLDER_ID, CREATE_FOLDER_INDEX])
check("mig-case-insensitive",
      upgrade_statements(1, {c.lower() for c in V3_COLS}, {x.lower() for x in V3_TABLES}),
      [CREATE_FOLDER_INDEX])
check("mig-collate-order", "COLLATE NOCASE UNIQUE" in CREATE_FOLDERS_TABLE
      and "UNIQUE COLLATE" not in CREATE_FOLDERS_TABLE, True)
destructive = [
    s for old in range(0, 6) for cols in (V1_COLS, V2_COLS, V3_COLS)
    for tables in (BASE_TABLES, V3_TABLES)
    for s in upgrade_statements(old, cols, tables)
    if "DROP" in s.upper() or "DELETE" in s.upper()
]
check("mig-never-drop-delete", destructive, [])


# ---- Real sqlite3 migration simulation ----
def columns_of(conn, table="CLIPBOARD"):
    return {row[1] for row in conn.execute(f"PRAGMA table_info({table})")}


def tables_of(conn):
    return {row[0] for row in conn.execute(
        "SELECT name FROM sqlite_master WHERE type='table'")}


def indexes_of(conn):
    return {row[0] for row in conn.execute(
        "SELECT name FROM sqlite_master WHERE type='index'")}


def run_migration(conn, old_version):
    statements = upgrade_statements(old_version, columns_of(conn), tables_of(conn))
    for statement in statements:
        conn.execute(statement)
    conn.commit()
    return statements


# v1 -> v3: no IMAGE_URI, no folders; rows must survive untouched.
conn = sqlite3.connect(":memory:")
conn.execute("CREATE TABLE CLIPBOARD (ID INTEGER PRIMARY KEY, "
             "TIMESTAMP INTEGER NOT NULL, PINNED TINYINT NOT NULL, TEXT TEXT)")
conn.executemany("INSERT INTO CLIPBOARD (TIMESTAMP, PINNED, TEXT) VALUES (?, ?, ?)",
                 [(1000, 1, "pinned note"), (2000, 0, "hello"), (3000, 0, None)])
conn.commit()
check("sql-v1-stmt-count", len(run_migration(conn, 1)), 4)
check("sql-v1-columns", columns_of(conn), V3_COLS)
check("sql-v1-tables", tables_of(conn), V3_TABLES)
check("sql-v1-index", "IDX_CLIPBOARD_FOLDER" in indexes_of(conn), True)
check("sql-v1-rows-preserved",
      conn.execute("SELECT TIMESTAMP, PINNED, TEXT, IMAGE_URI, FOLDER_ID "
                   "FROM CLIPBOARD ORDER BY ID").fetchall(),
      [(1000, 1, "pinned note", None, None), (2000, 0, "hello", None, None),
       (3000, 0, None, None, None)])
# Folder insert + case-insensitive UNIQUE actually enforced by the DDL.
conn.execute("INSERT INTO CLIPBOARD_FOLDERS (NAME, CREATED) VALUES ('Work', 111)")
try:
    conn.execute("INSERT INTO CLIPBOARD_FOLDERS (NAME, CREATED) VALUES ('work', 222)")
    dup_rejected = False
except sqlite3.IntegrityError:
    dup_rejected = True
check("sql-folder-nocase-unique", dup_rejected, True)
check("sql-folder-default-created",
      conn.execute("INSERT INTO CLIPBOARD_FOLDERS (NAME) VALUES ('Bank')").lastrowid is not None
      and conn.execute("SELECT CREATED FROM CLIPBOARD_FOLDERS WHERE NAME='Bank'").fetchone()[0],
      0)
# Assign a clip to the folder, then re-run migration: idempotent, no error.
work_id = conn.execute("SELECT ID FROM CLIPBOARD_FOLDERS WHERE NAME='Work'").fetchone()[0]
conn.execute("UPDATE CLIPBOARD SET FOLDER_ID=? WHERE TEXT='hello'", (work_id,))
conn.commit()
check("sql-v1-remigrate-stmts", run_migration(conn, 1), [CREATE_FOLDER_INDEX])
check("sql-v1-remigrate-rows",
      conn.execute("SELECT COUNT(*) FROM CLIPBOARD").fetchone()[0], 3)
check("sql-v1-assignment-kept",
      conn.execute("SELECT FOLDER_ID FROM CLIPBOARD WHERE TEXT='hello'").fetchone()[0], work_id)

# Folder-delete fallback mapping (storage nulls FOLDER_ID; selection -> ALL).
selection = work_id
conn.execute("UPDATE CLIPBOARD SET FOLDER_ID=NULL WHERE FOLDER_ID=?", (work_id,))
conn.execute("DELETE FROM CLIPBOARD_FOLDERS WHERE ID=?", (work_id,))
conn.commit()
selection = after_folder_deleted(selection, work_id)
check("sql-delete-selection-all", selection, SELECTION_ALL)
clips = conn.execute("SELECT FOLDER_ID, PINNED FROM CLIPBOARD ORDER BY ID").fetchall()
check("sql-delete-clips-unfiled", [c[0] for c in clips], [None, None, None])
check("sql-delete-all-matches",
      [matches_selection(selection, fid, bool(pin)) for fid, pin in clips],
      [True, True, True])
check("sql-delete-unfiled-matches",
      [matches_selection(SELECTION_UNFILED, fid, bool(pin)) for fid, pin in clips],
      [True, True, True])
check("sql-delete-pinned-matches",
      [matches_selection(SELECTION_PINNED, fid, bool(pin)) for fid, pin in clips],
      [True, False, False])
conn.close()

# v2 -> v3: IMAGE_URI present; no IMAGE_URI ALTER, image data preserved.
conn = sqlite3.connect(":memory:")
conn.execute("CREATE TABLE CLIPBOARD (ID INTEGER PRIMARY KEY, "
             "TIMESTAMP INTEGER NOT NULL, PINNED TINYINT NOT NULL, TEXT TEXT, "
             "IMAGE_URI TEXT)")
conn.executemany(
    "INSERT INTO CLIPBOARD (TIMESTAMP, PINNED, TEXT, IMAGE_URI) VALUES (?, ?, ?, ?)",
    [(1000, 0, "caption", "content://media/1"), (2000, 1, "note", None)])
conn.commit()
statements = run_migration(conn, 2)
check("sql-v2-stmt-count", len(statements), 3)
check("sql-v2-no-image-alter", any("IMAGE_URI" in s for s in statements), False)
check("sql-v2-columns", columns_of(conn), V3_COLS)
check("sql-v2-rows-preserved",
      conn.execute("SELECT TEXT, IMAGE_URI, FOLDER_ID FROM CLIPBOARD ORDER BY ID").fetchall(),
      [("caption", "content://media/1", None), ("note", None, None)])
check("sql-v2-remigrate-stmts", run_migration(conn, 2), [CREATE_FOLDER_INDEX])
conn.close()

# Fresh v3 install shape: CLIPBOARD created with FOLDER_ID already; the
# folders-table + index statements run cleanly, twice.
conn = sqlite3.connect(":memory:")
conn.execute("CREATE TABLE CLIPBOARD (ID INTEGER PRIMARY KEY, "
             "TIMESTAMP INTEGER NOT NULL, PINNED TINYINT NOT NULL, TEXT TEXT, "
             "IMAGE_URI TEXT, FOLDER_ID INTEGER)")
conn.commit()
check("sql-fresh-stmts", run_migration(conn, 2),
      [CREATE_FOLDERS_TABLE, CREATE_FOLDER_INDEX])
check("sql-fresh-tables", tables_of(conn), V3_TABLES)
check("sql-fresh-index", "IDX_CLIPBOARD_FOLDER" in indexes_of(conn), True)
# Blind re-execution of the fresh statements is safe (IF NOT EXISTS guards).
for statement in (CREATE_FOLDERS_TABLE, CREATE_FOLDER_INDEX):
    conn.execute(statement)
conn.commit()
check("sql-fresh-reexecute-ok", tables_of(conn), V3_TABLES)
check("sql-fresh-current-noop", run_migration(conn, 3), [])
conn.close()

# Downgrade-ignore: newer DB with an extra unknown column; migration is a
# no-op and the extra data is left exactly as found.
conn = sqlite3.connect(":memory:")
conn.execute("CREATE TABLE CLIPBOARD (ID INTEGER PRIMARY KEY, "
             "TIMESTAMP INTEGER NOT NULL, PINNED TINYINT NOT NULL, TEXT TEXT, "
             "IMAGE_URI TEXT, FOLDER_ID INTEGER, FUTURE_COL TEXT)")
conn.execute(CREATE_FOLDERS_TABLE)
conn.execute("INSERT INTO CLIPBOARD (TIMESTAMP, PINNED, TEXT, FUTURE_COL) "
             "VALUES (1000, 0, 'from the future', 'keep me')")
conn.commit()
check("sql-downgrade-stmts", run_migration(conn, 4), [])
check("sql-downgrade-extra-kept",
      conn.execute("SELECT TEXT, FUTURE_COL FROM CLIPBOARD").fetchall(),
      [("from the future", "keep me")])
check("sql-downgrade-columns-kept", "FUTURE_COL" in columns_of(conn), True)
conn.close()

print(f"{passed} passed, {failed} failed, {passed + failed} total")
sys.exit(1 if failed else 0)
