# Mirror of getCategoryForPrefKey secret/clipboard guards (audit 2026-12-21).
def category(key):
    lower=key.lower()
    if lower.startswith("gif_cred_") or "api_key" in lower or "_token" in lower or "secret" in lower or "password" in lower:
        return "API_KEYS"
    if key in ("last_dismissed_clipboard_text","last_dismissed_screenshot_uri","deleted_screenshot_uris"):
        return "CLIPBOARD"
    return "OTHER"
cases={"gif_cred_klipy_api_key":"API_KEYS","gemini_api_key":"API_KEYS","groq_token":"API_KEYS",
"last_dismissed_clipboard_text":"CLIPBOARD","theme_style":"OTHER","enable_clipboard_history":"OTHER"}
for k,v in cases.items(): assert category(k)==v,(k,category(k))
print(f"mirror {len(cases)}/{len(cases)} PASS")
