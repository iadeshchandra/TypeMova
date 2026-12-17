# SPDX-License-Identifier: GPL-3.0-only
"""Python mirror of the Phase 3 smart-clipboard Kotlin core.

Executable spec: same regexes/logic as
app/src/main/java/app/typemova/keyboard/clipboard/*.kt so behaviour is
provable without a JDK. Keep in lock-step with the Kotlin.
"""
import re
from datetime import datetime, timezone
from enum import Enum


class ClipType(Enum):
    TEXT = "TEXT"; LINK = "LINK"; EMAIL = "EMAIL"; PHONE = "PHONE"
    OTP = "OTP"; ADDRESS = "ADDRESS"; DATE = "DATE"; IMAGE = "IMAGE"


class ClipFilter(Enum):
    ALL = "ALL"; TEXT = "TEXT"; LINK = "LINK"; IMAGE = "IMAGE"; OTP = "OTP"
    ADDRESS = "ADDRESS"; PHONE = "PHONE"; EMAIL = "EMAIL"; DATE = "DATE"


OTP_STANDALONE = re.compile(r"^\d{4,8}$")
OTP_KEYWORDS = re.compile(r"\b(otp|code|verification|verify|pin|passcode|one[- ]?time|2fa|auth)\b", re.I)
OTP_CANDIDATE = re.compile(r"(?<!\d)\d{4,8}(?!\d)")
LINK_WHOLE = re.compile(r"^(https?://|www\.)[^\s]+$", re.I)
LINK_EMBEDDED = re.compile(r"(https?://|www\.)[^\s<>()\[\]{}'\"]+", re.I)
EMAIL = re.compile(r"^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$")
EMAIL_EMBEDDED = re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}")
BD_MOBILE = re.compile(r"^01[3-9]\d{8}$")
INTL_PHONE = re.compile(r"^\+\d{7,15}$")
PLAIN_LONG_DIGITS = re.compile(r"^\d{9,15}$")
PHONE_EMBEDDED = re.compile(r"(?<!\d)(\+8801[3-9]\d{8}|01[3-9]\d{8}|\+\d[\d\s\-()]{6,}\d)(?!\d)")
DATE_FORMATS = ["%Y-%m-%d", "%d/%m/%Y", "%d-%m-%Y", "%d %b %Y", "%b %d, %Y", "%B %d, %Y"]
DATE_EMBEDDED = re.compile(
    r"(\d{4}-\d{2}-\d{2}|\d{1,2}/\d{1,2}/\d{4}|\d{1,2}-\d{1,2}-\d{4}|"
    r"\d{1,2} (?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]* \d{4}|"
    r"(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]* \d{1,2}, \d{4})", re.I)
STREET_WORDS = re.compile(
    r"\b(street|st|road|rd|avenue|ave|lane|house|flat|apartment|apt|block|sector|"
    r"postal|zip|district|upazila|thana|village|para|nagar|bazar)\b\.?", re.I)


def extract_otp(text):
    t = text.strip()
    if OTP_STANDALONE.match(t):
        return t
    if not OTP_KEYWORDS.search(t):
        return None
    for m in OTP_CANDIDATE.finditer(t):
        window = t[max(0, m.start() - 40): m.end() + 20]
        if OTP_KEYWORDS.search(window):
            return m.group(0)
    return None


def is_phone(text):
    compact = re.sub(r"[\s\-()]", "", text.strip())
    return bool(BD_MOBILE.match(compact) or INTL_PHONE.match(compact)
                or PLAIN_LONG_DIGITS.match(compact))


def parse_date_millis(text):
    t = text.strip()
    for fmt in DATE_FORMATS:
        try:
            dt = datetime.strptime(t, fmt).replace(tzinfo=timezone.utc)
            return int(dt.timestamp() * 1000)
        except ValueError:
            continue
    return None


def is_address(text):
    t = text.strip()
    if not any(c.isdigit() for c in t) or not any(c.isalpha() for c in t):
        return False
    if STREET_WORDS.search(t):
        return True
    segments = [s.strip() for s in t.split(",") if s.strip()]
    return len(segments) >= 3 and any(any(c.isdigit() for c in s) for s in segments)


def classify(text, image_uri=None):
    if image_uri and image_uri.strip():
        return ClipType.IMAGE
    t = text.strip()
    if not t:
        return ClipType.TEXT
    if extract_otp(t) is not None:
        return ClipType.OTP
    if LINK_WHOLE.match(t):
        return ClipType.LINK
    if EMAIL.match(t):
        return ClipType.EMAIL
    if is_phone(t):
        return ClipType.PHONE
    if parse_date_millis(t) is not None:
        return ClipType.DATE
    if is_address(t):
        return ClipType.ADDRESS
    return ClipType.TEXT


def entities(text):
    found = []

    def add(ctype, regex, validate=lambda v: True):
        for m in regex.finditer(text):
            v = m.group(0).rstrip(".,;)")
            if v and validate(v):
                found.append((ctype, v, m.start(), m.start() + len(v)))

    add(ClipType.LINK, LINK_EMBEDDED)
    add(ClipType.EMAIL, EMAIL_EMBEDDED)
    add(ClipType.PHONE, PHONE_EMBEDDED, is_phone)
    add(ClipType.DATE, DATE_EMBEDDED, lambda v: parse_date_millis(v) is not None)
    code = extract_otp(text)
    if code:
        idx = text.find(code)
        if idx >= 0:
            found.append((ClipType.OTP, code, idx, idx + len(code)))
    rank = {ClipType.LINK: 0, ClipType.EMAIL: 1, ClipType.PHONE: 2,
            ClipType.DATE: 3, ClipType.OTP: 4}
    kept = []
    for e in sorted(found, key=lambda e: (e[2], rank[e[0]])):
        if all(not (e[2] < k[3] and k[2] < e[3]) for k in kept):
            kept.append(e)
    return sorted(kept, key=lambda e: e[2])


# ---- Policy ----
OTP_EXPIRY_MILLIS = 5 * 60 * 1000
SENSITIVE_EXPIRY_MILLIS = 5 * 60 * 1000


def should_store(is_sensitive, text, incognito, from_password, store_otp=False):
    if incognito or from_password or is_sensitive:
        return False
    if not text.strip():
        return False
    if not store_otp and classify(text) == ClipType.OTP:
        return False
    return True


def expires_at(ctype, is_sensitive, timestamp, pinned):
    if ctype == ClipType.OTP:
        return timestamp + OTP_EXPIRY_MILLIS
    if is_sensitive:
        return timestamp + SENSITIVE_EXPIRY_MILLIS
    return None


def is_expired(exp, now):
    return exp is not None and now >= exp


def matches_filter(ctype, cfilter):
    return cfilter == ClipFilter.ALL or ctype.name == cfilter.name


# ---- Actions ----
def url_encode(value):
    out = []
    for b in value.encode("utf-8"):
        c = chr(b)
        if b < 128 and (c.isalnum() or c in "-_.~"):
            out.append(c)
        else:
            out.append("%%%02X" % b)
    return "".join(out)


def to_international_digits(phone):
    digits = "".join(c for c in phone if c.isdigit())
    if BD_MOBILE.match(digits):
        return "880" + digits[1:]
    return digits


def actions_for(text):
    actions, seen = [], set()

    def emit(kind, label, uri, extra=None):
        extra = extra or {}
        key = kind + "|" + (uri if uri is not None else str(sorted(extra.items())))
        if key not in seen:
            seen.add(key)
            actions.append({"kind": kind, "label": label, "uri": uri, "extra": extra})

    code = extract_otp(text)
    if code:
        emit("PASTE_OTP", "Paste code", None, {"code": code})
    for ctype, value, _s, _e in entities(text):
        if ctype == ClipType.PHONE:
            intl = to_international_digits(value)
            emit("CALL", "Call", "tel:+" + intl)
            emit("WHATSAPP", "WhatsApp", "https://wa.me/" + intl)
        elif ctype == ClipType.LINK:
            url = "https://" + value if value.lower().startswith("www.") else value
            emit("OPEN_LINK", "Open link", url)
        elif ctype == ClipType.EMAIL:
            emit("WRITE_EMAIL", "Write email", "mailto:" + value)
        elif ctype == ClipType.DATE:
            millis = parse_date_millis(value)
            if millis is not None:
                emit("ADD_CALENDAR", "Add to calendar", None,
                     {"beginMillis": str(millis), "title": value})
    if classify(text) == ClipType.ADDRESS:
        emit("OPEN_MAPS", "Open in Maps", "geo:0,0?q=" + url_encode(text.strip()))
    return actions


# ---- Snippet search ----
REPLY_PREFIX = "reply:"


def is_reply(item):
    return item["kind"] == "REPLY" or (
        item["kind"] == "EXPANDER" and item["title"].lower().startswith(REPLY_PREFIX))


def effective_kind(item):
    return "REPLY" if is_reply(item) else item["kind"]


def display_title(item):
    if item["title"].lower().startswith(REPLY_PREFIX):
        return item["title"][len(REPLY_PREFIX):]
    return item["title"]


def search(items, query):
    q = query.strip().lower()
    if not q:
        return list(items)

    def rank(item):
        title = item["title"].lower()
        display = display_title(item).lower()
        if title.startswith(q) or display.startswith(q):
            return 0
        if q in title or q in display:
            return 1
        if q in item["body"].lower():
            return 2
        return None

    scored = [(rank(it), i, it) for i, it in enumerate(items)]
    return [it for r, _i, it in sorted(
        (s for s in scored if s[0] is not None), key=lambda s: (s[0], s[1]))]
