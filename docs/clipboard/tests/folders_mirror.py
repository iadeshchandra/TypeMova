# SPDX-License-Identifier: GPL-3.0-only
"""Python mirror of the Phase 3.5 folders / OTP-expiry Kotlin core.

Executable spec: same logic as
app/src/main/java/app/typemova/keyboard/clipboard/ClipFolders.kt and the
OTP-expiry additions in SmartClipPolicy.kt, so behaviour (including the
migration SQL, executed against real sqlite3 by run_folders_tests.py) is
provable without a JDK. Keep in lock-step with the Kotlin.
"""
import re
from collections import namedtuple

ClipFolder = namedtuple("ClipFolder", ["id", "name"])

# ---- FolderPolicy ----
SELECTION_ALL = 0
SELECTION_PINNED = -1
SELECTION_UNFILED = -2
MAX_NAME_LENGTH = 40

_WHITESPACE_RUN = re.compile(r"\s+")


def normalize_name(raw):
    collapsed = _WHITESPACE_RUN.sub(" ", raw).strip()
    if not collapsed:
        return None
    if len(collapsed) <= MAX_NAME_LENGTH:
        return collapsed
    return collapsed[:MAX_NAME_LENGTH].rstrip() or None


def is_duplicate(name, existing, exclude_id=None):
    normalized = normalize_name(name)
    if normalized is None:
        return False
    for folder in existing:
        if folder.id == exclude_id:
            continue
        other = normalize_name(folder.name)
        if other is not None and other.lower() == normalized.lower():
            return True
    return False


def validated_rename(raw, existing, exclude_id=None):
    normalized = normalize_name(raw)
    if normalized is None:
        return None
    return None if is_duplicate(normalized, existing, exclude_id) else normalized


def matches_selection(selection, clip_folder_id, is_pinned):
    if selection == SELECTION_ALL:
        return True
    if selection == SELECTION_PINNED:
        return bool(is_pinned)
    if selection == SELECTION_UNFILED:
        return clip_folder_id is None
    if selection > 0:
        return clip_folder_id == selection
    return False  # unknown negative selection: match nothing


def after_folder_deleted(selection, deleted_id):
    if deleted_id > 0 and selection == deleted_id:
        return SELECTION_ALL
    return selection


# ---- FolderMigration ----
DB_VERSION = 3

ADD_IMAGE_URI = "ALTER TABLE CLIPBOARD ADD COLUMN IMAGE_URI TEXT"
CREATE_FOLDERS_TABLE = (
    "CREATE TABLE IF NOT EXISTS CLIPBOARD_FOLDERS ("
    "ID INTEGER PRIMARY KEY, "
    "NAME TEXT NOT NULL COLLATE NOCASE UNIQUE, "
    "CREATED INTEGER NOT NULL DEFAULT 0)"
)
ADD_FOLDER_ID = "ALTER TABLE CLIPBOARD ADD COLUMN FOLDER_ID INTEGER"
CREATE_FOLDER_INDEX = (
    "CREATE INDEX IF NOT EXISTS IDX_CLIPBOARD_FOLDER ON CLIPBOARD(FOLDER_ID)"
)


def upgrade_statements(old_version, existing_columns, existing_tables):
    if old_version >= DB_VERSION:
        return []
    columns = {c.upper() for c in existing_columns}
    tables = {t.upper() for t in existing_tables}
    statements = []
    if old_version < 2 and "IMAGE_URI" not in columns:
        statements.append(ADD_IMAGE_URI)
    if "CLIPBOARD_FOLDERS" not in tables:
        statements.append(CREATE_FOLDERS_TABLE)
    if "FOLDER_ID" not in columns:
        statements.append(ADD_FOLDER_ID)
    statements.append(CREATE_FOLDER_INDEX)
    return statements


# ---- SmartClipPolicy OTP-expiry additions ----
OTP_EXPIRY_CHOICES_MINUTES = [1, 5, 15]
DEFAULT_OTP_EXPIRY_MINUTES = 5
OTP_EXPIRY_MILLIS = 5 * 60 * 1000
SENSITIVE_EXPIRY_MILLIS = 5 * 60 * 1000


def sanitize_otp_expiry_minutes(minutes):
    # Exact match only; anything else falls back to the default (never rounds).
    return minutes if minutes in OTP_EXPIRY_CHOICES_MINUTES else DEFAULT_OTP_EXPIRY_MINUTES


def otp_expiry_millis(minutes):
    return sanitize_otp_expiry_minutes(minutes) * 60_000


def expires_at(clip_type, is_sensitive_flag, timestamp, pinned,
               otp_expiry_millis_value=OTP_EXPIRY_MILLIS):
    """clip_type is the ClipType name string, e.g. "OTP" / "TEXT"."""
    if clip_type == "OTP":
        return timestamp + otp_expiry_millis_value
    if is_sensitive_flag:
        return timestamp + SENSITIVE_EXPIRY_MILLIS
    return None


def is_expired(clip_type, is_sensitive_flag, timestamp, pinned, now,
               otp_expiry_millis_value=OTP_EXPIRY_MILLIS):
    expiry = expires_at(clip_type, is_sensitive_flag, timestamp, pinned,
                        otp_expiry_millis_value)
    return expiry is not None and now >= expiry
