// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

/**
 * Pure action descriptors for clip entities. The UI layer turns a [ClipAction]
 * into an Android Intent; this file builds only strings, so URI construction
 * is unit-testable without android.net.Uri. URL-encoding is done manually.
 */
enum class ActionKind { CALL, WHATSAPP, OPEN_LINK, WRITE_EMAIL, OPEN_MAPS, ADD_CALENDAR, PASTE_OTP }

data class ClipAction(
    val kind: ActionKind,
    val label: String,
    val uri: String?,
    val extra: Map<String, String> = emptyMap()
)

object EntityActions {

    const val MAX_MAPS_QUERY_CHARS = 512

    fun actionsFor(text: String): List<ClipAction> {
        val actions = mutableListOf<ClipAction>()
        val seen = mutableSetOf<String>()
        fun emit(action: ClipAction) {
            val key = action.kind.name + "|" + (action.uri ?: action.extra.toString())
            if (seen.add(key)) actions += action
        }

        ClipClassifier.extractOtp(text)?.let { code ->
            emit(ClipAction(ActionKind.PASTE_OTP, "Paste code", null, mapOf("code" to code)))
        }
        for (entity in ClipClassifier.entities(text)) {
            when (entity.type) {
                ClipType.PHONE -> {
                    val intl = toInternationalDigits(entity.value)
                    emit(ClipAction(ActionKind.CALL, "Call", "tel:+" + intl))
                    emit(ClipAction(ActionKind.WHATSAPP, "WhatsApp", "https://wa.me/" + intl))
                }
                ClipType.LINK -> {
                    val url = if (entity.value.startsWith("www.", ignoreCase = true)) {
                        "https://" + entity.value
                    } else entity.value
                    emit(ClipAction(ActionKind.OPEN_LINK, "Open link", url))
                }
                ClipType.EMAIL ->
                    emit(ClipAction(ActionKind.WRITE_EMAIL, "Write email", "mailto:" + entity.value))
                ClipType.DATE -> {
                    val millis = ClipClassifier.parseDateMillis(entity.value)
                    if (millis != null) {
                        emit(
                            ClipAction(
                                ActionKind.ADD_CALENDAR, "Add to calendar", null,
                                mapOf("beginMillis" to millis.toString(), "title" to entity.value)
                            )
                        )
                    }
                }
                else -> Unit
            }
        }
        if (ClipClassifier.classify(text) == ClipType.ADDRESS) {
            emit(
                ClipAction(
                    ActionKind.OPEN_MAPS, "Open in Maps",
                    // Cap the query: a maps search never needs a whole document,
                    // and intent URIs have practical length limits.
                    "geo:0,0?q=" + urlEncode(text.trim().take(MAX_MAPS_QUERY_CHARS))
                )
            )
        }
        return actions
    }

    /**
     * Digits in international form for tel:/wa.me. A BD local mobile
     * (01[3-9]xxxxxxxx) gains the 880 country code; a leading '+' is dropped;
     * anything else is returned as bare digits (documented limit: wa.me needs
     * a country code the clip may not carry).
     */
    fun toInternationalDigits(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (Regex("""^01[3-9]\d{8}$""").matches(digits)) "880" + digits.substring(1) else digits
    }

    /** RFC 3986 percent-encoding for a query value; space becomes %20. */
    fun urlEncode(value: String): String {
        val sb = StringBuilder()
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val b = byte.toInt() and 0xFF
            val c = b.toChar()
            if (b < 128 && (c.isLetterOrDigit() || c == '-' || c == '_' || c == '.' || c == '~')) {
                sb.append(c)
            } else {
                sb.append('%').append(String.format("%02X", b))
            }
        }
        return sb.toString()
    }
}
