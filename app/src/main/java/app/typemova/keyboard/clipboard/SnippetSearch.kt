// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.clipboard

/**
 * Unified snippet search over pins, text-expander entries, and canned replies.
 * Pure Kotlin, no Android imports.
 *
 * Reply convention: an expander entry whose trigger (stored in [SnippetItem.title])
 * starts with the prefix `reply:` is a canned reply — e.g. trigger
 * `reply:thanks` expands the body as a one-tap reply. [effectiveKind] applies
 * the convention so storage needs no schema change; search matches against the
 * trigger with the prefix stripped as well as the raw title.
 */
enum class SnippetKind { PIN, EXPANDER, REPLY }

data class SnippetItem(val id: String, val title: String, val body: String, val kind: SnippetKind)

object SnippetSearch {

    const val REPLY_PREFIX = "reply:"
    const val MAX_QUERY_CHARS = 128
    const val MAX_BODY_SCAN_CHARS = 4096

    fun isReply(item: SnippetItem): Boolean =
        item.kind == SnippetKind.REPLY ||
            (item.kind == SnippetKind.EXPANDER && item.title.startsWith(REPLY_PREFIX, ignoreCase = true))

    fun effectiveKind(item: SnippetItem): SnippetKind =
        if (isReply(item)) SnippetKind.REPLY else item.kind

    /** Trigger with the `reply:` prefix stripped, for display/search. */
    fun displayTitle(item: SnippetItem): String =
        if (item.title.startsWith(REPLY_PREFIX, ignoreCase = true)) {
            item.title.substring(REPLY_PREFIX.length)
        } else item.title

    /**
     * Ranked search: title-prefix > title-contains > body-contains,
     * case-insensitive, stable within a rank (original order preserved).
     * Empty/blank query returns the items in original order.
     */
    fun search(items: List<SnippetItem>, query: String): List<SnippetItem> {
        val q = query.trim().take(MAX_QUERY_CHARS).lowercase()
        if (q.isEmpty()) return items
        fun rank(item: SnippetItem): Int? {
            val title = item.title.lowercase()
            val display = displayTitle(item).lowercase()
            return when {
                title.startsWith(q) || display.startsWith(q) -> 0
                title.contains(q) || display.contains(q) -> 1
                // Bounded body scan without a lowercase copy of a huge
                // template on every search keystroke.
                item.body.take(MAX_BODY_SCAN_CHARS).contains(q, ignoreCase = true) -> 2
                else -> null
            }
        }
        return items.withIndex()
            .mapNotNull { (index, item) -> rank(item)?.let { Triple(it, index, item) } }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }
    }
}
