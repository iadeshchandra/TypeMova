// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import com.leanbitlab.leantype.gif.Contract
import com.leanbitlab.leantype.gif.GifException
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Provider HTTP clients. BYOK only: the key comes from plugin settings via the
 * contract credential fields; no key is embedded (open-source law). Queries go
 * only to the provider the user configured. Family-safe rating by default.
 * NOTE: endpoints/params follow public API docs from knowledge; live behaviour
 * is unverified until a user key exists — errors surface honestly via GifException.
 * Queue 6 (M10) honest limit: GIPHY requires the key as the api_key query
 * parameter and KLIPY requires it as a URL path segment; neither offers
 * header auth, so the key cannot leave the URL. It is therefore never
 * logged, never put in an error message, redirects are not followed, and
 * the keyboard's log scrubber redacts both shapes if one ever appears.
 */
object JsonBridge {
    // Depth-capped: a hostile/broken provider payload must not stack-overflow
    // the conversion. Real provider pages nest ~5 deep.
    fun toGeneric(v: Any?, depth: Int = 0): Any? {
        if (depth > 32) return null
        return when (v) {
            is JSONObject -> v.keys().asSequence()
                .associateWith { toGeneric(v.get(it), depth + 1) }
            is JSONArray -> (0 until minOf(v.length(), 500)).map { toGeneric(v.get(it), depth + 1) }
            JSONObject.NULL -> null
            else -> v
        }
    }
}

object Http {
    const val MAX_JSON_CHARS = 2_000_000

    @Suppress("UNCHECKED_CAST")
    fun getJson(url: String): Map<*, *> {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000; conn.readTimeout = 15_000
        // Queue 6 (M10/M12): never auto-follow; the key-bearing URL must
        // not be replayed to a redirect target.
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("User-Agent", "TypeMova-GIF-Plugin/0.1")
        try {
            when (conn.responseCode) {
                200 -> Unit
                401, 403 -> throw GifException(Contract.ERR_DENIED, "Provider rejected the API key")
                429 -> throw GifException(Contract.ERR_RATE_LIMITED, "Provider rate limit reached")
                else -> throw GifException(Contract.ERR_NETWORK, "Provider HTTP ${conn.responseCode}")
            }
            // Bounded read: provider JSON pages are tens of KB, never MBs.
            val text = conn.inputStream.bufferedReader().use { reader ->
                val sb = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    sb.append(buffer, 0, read)
                    if (sb.length > MAX_JSON_CHARS) {
                        throw GifException(Contract.ERR_NETWORK, "Provider response too large")
                    }
                }
                sb.toString()
            }
            return JsonBridge.toGeneric(JSONObject(text)) as? Map<*, *>
                ?: throw GifException(Contract.ERR_NETWORK, "Provider response not an object")
        } catch (e: GifException) { throw e }
        // IOException messages can embed the key-bearing URL; never surface them raw.
        catch (e: IOException) { throw GifException(Contract.ERR_NETWORK, "network error") }
        finally { conn.disconnect() }
    }
    fun q(s: String): String = URLEncoder.encode(s.take(512), "UTF-8")
}

class GiphyClient(private val apiKey: String) {
    private fun endpoint(kind: Int, action: String) =
        "https://api.giphy.com/v1/${if (kind == Contract.KIND_STICKER) "stickers" else "gifs"}/$action"
    fun search(kind: Int, query: String, pos: String?, limit: Int): ParsedPage {
        val offset = (pos?.toIntOrNull() ?: 0).coerceIn(0, 100_000)
        val url = "${endpoint(kind, "search")}?api_key=${Http.q(apiKey)}&q=${Http.q(query)}" +
            "&limit=$limit&offset=$offset&rating=pg&bundle=messaging_non_clips"
        return ProviderParsing.parseGiphy(Http.getJson(url), kind)
    }
    fun trending(kind: Int, pos: String?, limit: Int): ParsedPage {
        val offset = (pos?.toIntOrNull() ?: 0).coerceIn(0, 100_000)
        val url = "${endpoint(kind, "trending")}?api_key=${Http.q(apiKey)}" +
            "&limit=$limit&offset=$offset&rating=pg&bundle=messaging_non_clips"
        return ProviderParsing.parseGiphy(Http.getJson(url), kind)
    }
}

class KlipyClient(private val apiKey: String) {
    private fun kindPath(kind: Int) = when (kind) {
        Contract.KIND_STICKER -> "stickers"
        Contract.KIND_MEME -> "memes"
        Contract.KIND_ANIMATED_EMOJI -> "animated-emojis"
        else -> "gifs"
    }
    fun search(kind: Int, query: String, pos: String?, limit: Int): ParsedPage {
        val page = (pos?.toIntOrNull() ?: 1).coerceIn(1, 10_000)
        val url = "https://api.klipy.com/api/v1/${Http.q(apiKey)}/${kindPath(kind)}/search" +
            "?q=${Http.q(query)}&page=$page&per_page=$limit&rating=pg"
        return ProviderParsing.parseKlipy(Http.getJson(url), kind)
    }
    fun trending(kind: Int, pos: String?, limit: Int): ParsedPage {
        val page = (pos?.toIntOrNull() ?: 1).coerceIn(1, 10_000)
        val url = "https://api.klipy.com/api/v1/${Http.q(apiKey)}/${kindPath(kind)}/trending" +
            "?page=$page&per_page=$limit&rating=pg"
        return ProviderParsing.parseKlipy(Http.getJson(url), kind)
    }
}
