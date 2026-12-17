# SPDX-License-Identifier: GPL-3.0-only
"""Runs the smart-clipboard mirror cases (lock-step with SmartClipboardTest.kt)."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from smart_clipboard_mirror import (  # noqa: E402
    ClipFilter, ClipType, actions_for, classify, display_title, effective_kind,
    entities, expires_at, extract_otp, is_expired, is_reply, matches_filter,
    parse_date_millis, search, should_store, url_encode,
)

passed = failed = 0


def check(name, actual, expected):
    global passed, failed
    if actual == expected:
        passed += 1
    else:
        failed += 1
        print(f"FAIL {name}: expected {expected!r}, got {actual!r}")


# OTP
check("otp-classify", classify("123456"), ClipType.OTP)
check("otp-4", extract_otp("1234"), "1234")
check("otp-8", extract_otp(" 12345678 "), "12345678")
check("otp-embedded", extract_otp("Your OTP is 483920. Do not share."), "483920")
check("otp-verification", extract_otp("verification code: 9021"), "9021")
check("otp-passcode", classify("Your one-time passcode is 778899"), ClipType.OTP)
check("order-not-otp", extract_otp("Order 483920 shipped yesterday"), None)
check("price-not-otp", extract_otp("Price is 1299.50 taka"), None)
check("currency-text", classify("$1,299"), ClipType.TEXT)
check("phone-not-otp", extract_otp("Call 01712345678 for the code"), None)
check("9digit-phone", classify("123456789"), ClipType.PHONE)

# Whole-clip classification
check("link-https", classify("https://example.com/a?b=1"), ClipType.LINK)
check("link-www", classify("www.example.com"), ClipType.LINK)
check("email", classify("adesh@example.com"), ClipType.EMAIL)
check("phone-bd", classify("01712345678"), ClipType.PHONE)
check("phone-intl", classify("+8801712345678"), ClipType.PHONE)
check("phone-sep", classify("+1 (415) 555-0132"), ClipType.PHONE)
check("date-iso", classify("2026-12-17"), ClipType.DATE)
check("date-slash", classify("17/12/2026"), ClipType.DATE)
check("date-dmy", classify("17 Dec 2026"), ClipType.DATE)
check("date-mdy", classify("Dec 17, 2026"), ClipType.DATE)
check("date-millis", parse_date_millis("2026-12-17"), 1797465600000)
check("date-invalid", parse_date_millis("2026-13-40"), None)
check("date-invalid-text", classify("2026-13-40"), ClipType.TEXT)
check("address-bd", classify("House 12, Road 5, Dhanmondi, Dhaka 1205"), ClipType.ADDRESS)
check("address-street", classify("221B Baker Street, London"), ClipType.ADDRESS)
check("plain-text", classify("see you tomorrow"), ClipType.TEXT)
check("image", classify("caption", image_uri="content://media/1"), ClipType.IMAGE)
check("empty", classify(""), ClipType.TEXT)

text = "Mail adesh@example.com or see https://example.com/x, call 01712345678 on 17 Dec 2026"
ents = entities(text)
check("entities-types", [e[0] for e in ents],
      [ClipType.EMAIL, ClipType.LINK, ClipType.PHONE, ClipType.DATE])
check("entities-span", text[ents[0][2]:ents[0][3]], "adesh@example.com")

# Actions
phone_actions = actions_for("01712345678")
check("call-uri", any(a["kind"] == "CALL" and a["uri"] == "tel:+8801712345678"
                      for a in phone_actions), True)
check("wa-uri", any(a["kind"] == "WHATSAPP" and a["uri"] == "https://wa.me/8801712345678"
                    for a in phone_actions), True)
check("www-action", any(a["kind"] == "OPEN_LINK" and a["uri"] == "https://www.example.com"
                        for a in actions_for("www.example.com")), True)
check("mailto", any(a["kind"] == "WRITE_EMAIL" and a["uri"] == "mailto:adesh@example.com"
                    for a in actions_for("adesh@example.com")), True)
check("geo", any(a["kind"] == "OPEN_MAPS"
                 and a["uri"] == "geo:0,0?q=House%2012%2C%20Road%205%2C%20Dhaka"
                 for a in actions_for("House 12, Road 5, Dhaka")), True)
cal = [a for a in actions_for("2026-12-17") if a["kind"] == "ADD_CALENDAR"][0]
check("cal-millis", cal["extra"]["beginMillis"], "1797465600000")
otp = [a for a in actions_for("Your OTP is 483920") if a["kind"] == "PASTE_OTP"][0]
check("otp-action", otp["extra"]["code"], "483920")
check("url-encode", url_encode("a b&c"), "a%20b%26c")

# Policy
check("store-ok", should_store(False, "hello", False, False), True)
check("store-incognito", should_store(False, "hello", True, False), False)
check("store-password", should_store(False, "hello", False, True), False)
check("store-sensitive", should_store(True, "hello", False, False), False)
check("store-blank", should_store(False, "  ", False, False), False)
check("store-otp-denied", should_store(False, "123456", False, False), False)
check("store-otp-allowed", should_store(False, "123456", False, False, store_otp=True), True)
t = 1_000_000
check("expiry-otp", expires_at(ClipType.OTP, False, t, False), t + 300_000)
check("expiry-otp-pinned", expires_at(ClipType.OTP, False, t, True), t + 300_000)
check("expiry-sensitive-pinned", expires_at(ClipType.TEXT, True, t, True), t + 300_000)
check("expiry-pinned", expires_at(ClipType.TEXT, False, t, True), None)
check("expiry-link", expires_at(ClipType.LINK, False, t, False), None)
check("expired-at", is_expired(expires_at(ClipType.OTP, False, t, True), t + 300_000), True)
check("not-expired", is_expired(expires_at(ClipType.OTP, False, t, False), t + 299_999), False)
check("never-expires", is_expired(None, 2**63 - 1), False)
check("filter-all", matches_filter(ClipType.TEXT, ClipFilter.ALL), True)
check("filter-otp", matches_filter(ClipType.OTP, ClipFilter.OTP), True)
check("filter-mismatch", matches_filter(ClipType.OTP, ClipFilter.TEXT), False)
check("filter-image", matches_filter(ClipType.IMAGE, ClipFilter.IMAGE), True)
check("filter-link-email", matches_filter(ClipType.LINK, ClipFilter.EMAIL), False)
check("filter-date", matches_filter(ClipType.DATE, ClipFilter.DATE), True)

# Snippet search
items = [
    {"id": "1", "title": "address", "body": "House 12, Dhaka", "kind": "PIN"},
    {"id": "2", "title": "addr-work", "body": "Office address here", "kind": "EXPANDER"},
    {"id": "3", "title": "thanks", "body": "Thank you, address noted", "kind": "EXPANDER"},
    {"id": "4", "title": "reply:thanks", "body": "Thanks a lot!", "kind": "EXPANDER"},
]
check("search-empty", [i["id"] for i in search(items, "")], ["1", "2", "3", "4"])
check("search-addr", [i["id"] for i in search(items, "ADDR")], ["1", "2", "3"])
check("search-thanks", [i["id"] for i in search(items, "thanks")], ["3", "4"])
check("search-none", search(items, "zzz"), [])
check("reply-detect", is_reply(items[3]), True)
check("reply-not", is_reply(items[2]), False)
check("reply-kind", effective_kind(items[3]), "REPLY")
check("reply-title", display_title(items[3]), "thanks")
check("pin-kind", effective_kind(items[0]), "PIN")

print(f"{passed} passed, {failed} failed, {passed + failed} total")
sys.exit(1 if failed else 0)
