// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

/**
 * Queue 6 (audit M10): secrets must not reach logs or a shared log file.
 * Applied centrally in Log (every line, before storage and logcat) and
 * again line-by-line in AboutScreen when a log is saved/shared, because
 * logcat can also carry lines this process did not write through Log.
 *
 * Redacts: URL query strings and fragments (keys ride there for
 * Gemini/GIPHY), KLIPY's key-in-path segment, Authorization/Bearer
 * values, key=value secret pairs, and well-known key shapes. Ordinary
 * text, class names and stack traces pass through untouched.
 */
object LogScrubber {
    const val REDACTED = "[redacted]"

    // https://host/path?query#frag -> https://host/path?[redacted]
    // The path itself is kept except KLIPY, whose key IS a path segment.
    private val URL_WITH_QUERY = Regex("""(https?://[^\s"'<>]+?)[?#][^\s"'<>]*""")
    private val KLIPY_KEY_PATH = Regex("""(api\.klipy\.com/api/v1/)[^/\s"'<>]+""")
    private val BEARER = Regex("""(?i)\bBearer\s+[A-Za-z0-9._\-+/=]{8,}""")
    private val AUTH_HEADER = Regex("""(?i)\b(Authorization|x-goog-api-key|x-api-key|api[-_ ]?key)\s*[:=]\s*[^\s,;"']+""")
    private val SECRET_PAIR = Regex(
        """(?i)\b(api[_-]?key|access[_-]?token|refresh[_-]?token|auth[_-]?token|token|secret|password|passwd|key)\s*=\s*[^\s&;,"]+"""
    )
    // Well-known provider key shapes, wherever they appear bare.
    private val KEY_SHAPES = listOf(
        Regex("""AIza[0-9A-Za-z_\-]{20,}"""),          // Google / Gemini
        Regex("""gsk_[0-9A-Za-z]{20,}"""),             // Groq
        Regex("""sk-(?:ant-|proj-)?[0-9A-Za-z_\-]{20,}"""), // OpenAI-style
        Regex("""hf_[0-9A-Za-z]{20,}"""),              // Hugging Face
        Regex("""gh[pousr]_[0-9A-Za-z]{20,}"""),       // GitHub tokens
        Regex("""xox[baprs]-[0-9A-Za-z\-]{10,}""")     // Slack-style
    )

    fun scrub(text: String): String {
        if (text.isEmpty()) return text
        var out = KLIPY_KEY_PATH.replace(text) { "${it.groupValues[1]}$REDACTED" }
        out = URL_WITH_QUERY.replace(out) { "${it.groupValues[1]}?$REDACTED" }
        out = BEARER.replace(out, "Bearer $REDACTED")
        out = AUTH_HEADER.replace(out) { "${it.groupValues[1]}: $REDACTED" }
        out = SECRET_PAIR.replace(out) { "${it.groupValues[1]}=$REDACTED" }
        for (shape in KEY_SHAPES) out = shape.replace(out, REDACTED)
        return out
    }

    /**
     * For provider response bodies: never log the body. Length only —
     * the body can echo the user's typed text back.
     */
    fun describeBody(body: String?): String = "body ${body?.length ?: 0} chars (not logged)"

    /** Scrubbed + capped, for error messages shown to the user. */
    fun scrubCapped(text: String, maxChars: Int = 300): String {
        val scrubbed = scrub(text)
        return if (scrubbed.length <= maxChars) scrubbed
        else scrubbed.take(maxChars) + "…"
    }
}
