# Python mirror of PlaintextKeyMigration.isPlaintextKeyPref / keysToWipe
# (security queue 2, audit H1/H2) + the backup isInBackup exclusion.
# Pref-key values are the real SettingsWithoutKey constants on main.
PLAINTEXT_AI_KEYS = {"gemini_api_key", "groq_token", "huggingface_token"}
GIF_PREFIX = "gif_cred_"
FLAG_KEY = "security_migration_plaintext_key_wipe_version"
CURRENT_VERSION = 1

def is_plaintext_key_pref(key):
    return key in PLAINTEXT_AI_KEYS or key.startswith(GIF_PREFIX)

def keys_to_wipe(keys):
    return [k for k in keys if is_plaintext_key_pref(k)]

def run_migration(main, protected):
    """Mirror of PlaintextKeyMigration.run over two dict stores."""
    if main.get(FLAG_KEY, 0) >= CURRENT_VERSION:
        return False
    for k in keys_to_wipe(list(protected)):
        del protected[k]
    for k in keys_to_wipe(list(main)):
        del main[k]
    main[FLAG_KEY] = CURRENT_VERSION
    return True

def category(key):  # unchanged queue-1 categorisation, for the isInBackup mirror
    lower = key.lower()
    if lower.startswith("gif_cred_") or "api_key" in lower or "_token" in lower \
            or "secret" in lower or "password" in lower:
        return "API_KEYS"
    return "GENERAL_SETTINGS"

def is_in_backup(key, categories):
    return (key != "pref_library_checksum"  # neverRestoredKeys (representative)
            and not is_plaintext_key_pref(key)
            and category(key) in categories)

checks = 0
def check(cond, label):
    global checks
    checks += 1
    assert cond, label

# isPlaintextKeyPref: exact set + prefix, lookalikes survive
for k in ["gemini_api_key", "groq_token", "huggingface_token",
          "gif_cred_klipy_api_key", "gif_cred_giphy_api_key", "gif_cred_x_token"]:
    check(is_plaintext_key_pref(k), k)
for k in ["gemini_model", "groq_model", "huggingface_model", "huggingface_endpoint",
          "ai_provider", "pref_gif_provider", "theme_style", FLAG_KEY, "gif_cred"]:
    check(not is_plaintext_key_pref(k), k)

# keysToWipe selects exactly the copies, order preserved
seed = ["theme_style", "gemini_api_key", "gif_cred_klipy_api_key", "groq_token",
        "huggingface_token", "gemini_model"]
check(keys_to_wipe(seed) == ["gemini_api_key", "gif_cred_klipy_api_key",
                             "groq_token", "huggingface_token"], "keys_to_wipe")

# Migration: wipes both stores, keeps settings, sets flag, idempotent
main = {k: "plain" for k in seed}; main["theme_style"] = "keep"
protected = {"gemini_api_key": "plain", "gif_cred_klipy_api_key": "plain",
             "protected_setting": "keep-too"}
check(run_migration(main, protected) is True, "first run")
check(main == {"theme_style": "keep", "gemini_model": "plain", FLAG_KEY: 1}, f"main {main}")
check(protected == {"protected_setting": "keep-too"}, f"protected {protected}")
check(run_migration(main, protected) is False, "second run is no-op")

# Clean install: just records the flag
main, protected = {}, {}
check(run_migration(main, protected) is True and main == {FLAG_KEY: 1}, "clean install")

# Flag removed (old-backup restore) + residue back -> wipes again
main = {"gemini_api_key": "plain", "gif_cred_klipy_api_key": "plain"}; protected = {}
check(run_migration(main, protected) is True and main == {FLAG_KEY: 1}, "re-run after flag loss")

# Backup: plaintext copies never exported/restored, even with API_KEYS selected;
# categorisation itself unchanged (they still categorise as API_KEYS).
all_cats = {"API_KEYS", "GENERAL_SETTINGS"}
for k in ["gemini_api_key", "groq_token", "huggingface_token", "gif_cred_klipy_api_key"]:
    check(category(k) == "API_KEYS", f"category {k}")
    check(not is_in_backup(k, all_cats), f"is_in_backup {k}")
check(is_in_backup("theme_style", all_cats), "theme still backed up")
check(not is_in_backup("theme_style", {"API_KEYS"}), "category filter intact")

print(f"mirror queue2 {checks}/{checks} PASS")
