// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

/**
 * Pure cache policy for plugin thumbnails/media: size-capped LRU by bytes.
 * The Android layer stores files; this decides eviction. Default cap 50 MB,
 * user-clearable from plugin settings (blueprint: limit + clear control).
 */
class CachePolicy(val maxBytes: Long = DEFAULT_MAX_BYTES) {
    data class Entry(val key: String, val bytes: Long, val lastAccessMs: Long)

    /** Keys to evict so total <= maxBytes, oldest-access first; never evicts [keepKey]. */
    fun evictions(entries: List<Entry>, keepKey: String? = null): List<String> {
        var total = entries.sumOf { it.bytes }
        if (total <= maxBytes) return emptyList()
        val out = mutableListOf<String>()
        for (e in entries.sortedBy { it.lastAccessMs }) {
            if (total <= maxBytes) break
            if (e.key == keepKey) continue
            out.add(e.key); total -= e.bytes
        }
        return out
    }

    fun fits(bytes: Long): Boolean = bytes in 1..maxBytes

    companion object { const val DEFAULT_MAX_BYTES: Long = 50L * 1024 * 1024 }
}
