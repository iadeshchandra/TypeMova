// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.emoji

/**
 * Ranked search over [EmojiSearchSeed] plus merge with the dictionary
 * search results (Batch B finishing: emoji-seed panel wiring).
 *
 * The panel's existing search needs a downloaded dictionary and knows no
 * Bangla/Banglish; the seed needs no download and is authored for exactly
 * that. Seed results therefore come first and dictionary results follow,
 * deduped — and when no dictionary is present the seed still answers.
 *
 * Ranking tiers, best first, deduped across tiers:
 *  1. exact whole-query term ("hashi", "হাসি", "হাসতে হাসতে")
 *  2. whole-query prefix of a term, shorter (closer) terms first
 *     ("bhalo" -> "bhalobasha")
 *  3. per-token exact/prefix for multi-word queries ("ami khushi")
 *  4. substring of a term, only for queries of 2+ characters
 *     ("ashi" inside "hashi"); shorter terms first
 * Within a term, the seed's authored order (best match first) is kept.
 * Pure Kotlin; scanning the seed's ~1k terms per keystroke is trivial.
 */
object EmojiSeedSearch {

    const val DEFAULT_LIMIT: Int = 60

    fun search(query: String, limit: Int = DEFAULT_LIMIT): List<String> {
        val q = normalize(query)
        if (q.isEmpty() || limit <= 0) return emptyList()
        val out = LinkedHashSet<String>()

        fun addTier(terms: List<String>) {
            for (term in terms) {
                EmojiSearchSeed.terms[term]?.let { out.addAll(it) }
                if (out.size >= limit) return
            }
        }

        // 1. exact whole query
        addTier(listOf(q))
        // 2. whole-query prefix, closest terms first
        addTier(
            EmojiSearchSeed.terms.keys
                .filter { it.length > q.length && it.startsWith(q) }
                .sortedWith(compareBy({ it.length }, { it }))
        )
        // 3. multi-word: each token exact, then token prefix
        val tokens = q.split(' ').filter { it.isNotEmpty() }
        if (tokens.size > 1) {
            addTier(tokens)
            for (token in tokens) {
                addTier(
                    EmojiSearchSeed.terms.keys
                        .filter { it.length > token.length && it.startsWith(token) }
                        .sortedWith(compareBy({ it.length }, { it }))
                )
            }
        }
        // 4. substring, guarded so one letter does not flood the panel
        if (q.length >= 2) {
            addTier(
                EmojiSearchSeed.terms.keys
                    .filter { q in it && !it.startsWith(q) }
                    .sortedWith(compareBy({ it.length }, { it }))
            )
        }
        return out.take(limit)
    }

    /**
     * Panel result list: seed matches first (Bangla/Banglish, no download),
     * then dictionary matches the seed did not already cover.
     */
    fun merge(
        query: String,
        dictionaryResults: List<String>,
        limit: Int = DEFAULT_LIMIT
    ): List<String> {
        if (limit <= 0) return emptyList()
        val out = LinkedHashSet<String>()
        out.addAll(search(query, limit))
        for (emoji in dictionaryResults) {
            if (out.size >= limit) break
            out.add(emoji)
        }
        return out.take(limit)
    }

    private fun normalize(query: String): String =
        query.trim().lowercase().replace(WHITESPACE, " ")

    private val WHITESPACE = Regex("\\s+")
}
