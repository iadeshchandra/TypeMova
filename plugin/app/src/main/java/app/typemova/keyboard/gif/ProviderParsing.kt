// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

/**
 * Pure mapping from provider JSON (already decoded to generic Map/List by the
 * platform JSON layer) to engine items. No Android imports: unit-testable and
 * mirror-tested. Field names follow public GIPHY/KLIPY API shapes; live
 * responses are NOT verified until a user key exists (honest limit).
 */
data class ParsedItem(
    val id: String, val kind: Int, val previewUrl: String, val mediaUrl: String,
    val width: Int, val height: Int, val attribution: String?
)
data class ParsedPage(val items: List<ParsedItem>, val nextPos: String?)

object ProviderParsing {
    const val MAX_ITEMS = 100
    const val MAX_URL_CHARS = 2048

    private fun saneDim(value: Int?): Int = (value ?: 200).coerceIn(1, 4096)
    private fun saneUrl(value: String?): String? =
        value?.takeIf { it.length in 1..MAX_URL_CHARS && it.startsWith("https://") }
    private fun Map<*, *>.str(k: String): String? = this[k] as? String
    private fun Map<*, *>.int(k: String): Int? =
        (this[k] as? Number)?.toInt() ?: (this[k] as? String)?.toIntOrNull()
    private fun Map<*, *>.obj(k: String): Map<*, *>? = this[k] as? Map<*, *>
    private fun Map<*, *>.arr(k: String): List<*> = this[k] as? List<*> ?: emptyList<Any>()

    /** GIPHY: data[] {id, images:{fixed_width:{url,width,height}, original:{url,...}}},
     *  pagination {offset,count,total_count}. Stickers use same shape. */
    fun parseGiphy(root: Map<*, *>, kind: Int): ParsedPage {
        val items = root.arr("data").take(MAX_ITEMS).mapNotNull { raw ->
            val d = raw as? Map<*, *> ?: return@mapNotNull null
            val images = d.obj("images") ?: return@mapNotNull null
            val preview = images.obj("fixed_width") ?: images.obj("downsized") ?: return@mapNotNull null
            val original = images.obj("original") ?: preview
            val id = d.str("id") ?: return@mapNotNull null
            val previewUrl = saneUrl(preview.str("url")) ?: return@mapNotNull null
            val mediaUrl = saneUrl(original.str("url")) ?: previewUrl
            ParsedItem(id, kind, previewUrl, mediaUrl,
                saneDim(preview.int("width")), saneDim(preview.int("height")),
                d.str("username")?.takeIf { it.isNotBlank() })
        }
        val pg = root.obj("pagination")
        val next = pg?.let {
            val offset = it.int("offset") ?: 0; val count = it.int("count") ?: items.size
            val total = it.int("total_count") ?: 0
            if (offset + count < total) (offset + count).toString() else null
        }
        return ParsedPage(items, next)
    }

    /** KLIPY: data {data[] {id, file:{hd:{gif:{url,width,height}}, md:{...}}}, current_page, has_next}.
     *  Tolerant to flat variants: preview falls back across renditions. */
    fun parseKlipy(root: Map<*, *>, kind: Int): ParsedPage {
        val data = root.obj("data") ?: root
        val items = data.arr("data").take(MAX_ITEMS).mapNotNull { raw ->
            val d = raw as? Map<*, *> ?: return@mapNotNull null
            val id = d.str("id") ?: d.int("id")?.toString() ?: return@mapNotNull null
            val file = d.obj("file")
            val renditions = listOf("md", "hd", "sm", "xs").mapNotNull { file?.obj(it) }
            fun pickUrl(r: Map<*, *>?): String? =
                r?.obj("gif")?.str("url") ?: r?.obj("webp")?.str("url") ?: r?.str("url")
            val previewUrl = saneUrl(
                renditions.firstNotNullOfOrNull { pickUrl(it) } ?: d.str("preview_url")
            ) ?: return@mapNotNull null
            val mediaUrl = saneUrl(
                renditions.asReversed().firstNotNullOfOrNull { pickUrl(it) }
            ) ?: previewUrl
            val dims = renditions.firstOrNull()?.obj("gif") ?: renditions.firstOrNull()
            ParsedItem(id, kind, previewUrl, mediaUrl,
                saneDim(dims?.int("width")), saneDim(dims?.int("height")),
                d.str("title")?.takeIf { it.isNotBlank() })
        }
        val hasNext = data["has_next"] as? Boolean ?: false
        val page = data.int("current_page") ?: 1
        return ParsedPage(items, if (hasNext) (page + 1).toString() else null)
    }
}
