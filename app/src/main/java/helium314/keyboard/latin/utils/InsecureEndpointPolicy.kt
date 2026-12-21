// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.utils

import java.net.IDN
import java.net.URL

/**
 * Queue 6 (audit M2): "Allow insecure connections" is scoped to ONE host
 * at a time — the custom endpoint host the user had entered when they
 * turned it on — never trust-all for any host. Changing the endpoint to
 * a new host does not carry the allowance; the user opts in again for
 * that host. Built-in provider hosts are never bypassed, even if a
 * stored set somehow contains them (defence in depth: the UI also
 * refuses to add them).
 *
 * The legacy global boolean (ai_allow_insecure_connections=true) is NOT
 * migrated: it meant "any host", so honouring it would keep the hole.
 * Users who relied on it re-enable once, for their endpoint host.
 */
object InsecureEndpointPolicy {

    /** Built-in AI provider domains: certificate always checked. */
    private val BUILT_IN_SUFFIXES = listOf("openai.com", "groq.com", "googleapis.com")

    fun normalizeHost(rawHost: String?): String? {
        var host = rawHost?.trim()?.lowercase().orEmpty()
        if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length - 1)
        host = host.trimEnd('.')
        if (host.isEmpty() || host.any { it.isWhitespace() }) return null
        // Compare in ASCII so a Unicode spelling cannot dodge the set.
        return try {
            if (':' in host) host else IDN.toASCII(host).lowercase().trimEnd('.')
        } catch (e: Exception) {
            null
        }
    }

    fun hostOf(endpoint: String): String? = try {
        normalizeHost(URL(endpoint.trim()).host)
    } catch (e: Exception) {
        null
    }

    fun isBuiltInHost(host: String?): Boolean {
        val normalized = normalizeHost(host) ?: return false
        return BUILT_IN_SUFFIXES.any { normalized == it || normalized.endsWith(".$it") }
    }

    /** May the UI offer/store an insecure allowance for this endpoint? */
    fun canOptIn(endpoint: String): Boolean {
        val host = hostOf(endpoint) ?: return false
        return !isBuiltInHost(host)
    }

    /**
     * The gate used before cleartext HTTP or TLS-bypass: the endpoint's
     * exact host must be in the user-approved set and not built-in.
     * Scheme must be http/https; anything else is refused outright.
     */
    fun isInsecureAllowed(endpoint: String, allowedHosts: Set<String>): Boolean {
        val url = try {
            URL(endpoint.trim())
        } catch (e: Exception) {
            return false
        }
        if (!url.protocol.equals("http", ignoreCase = true) &&
            !url.protocol.equals("https", ignoreCase = true)
        ) return false
        val host = normalizeHost(url.host) ?: return false
        if (isBuiltInHost(host)) return false
        return allowedHosts.any { normalizeHost(it) == host }
    }

    /** Set with [endpoint]'s host added/removed; built-ins never added. */
    fun withOptIn(allowedHosts: Set<String>, endpoint: String, enabled: Boolean): Set<String> {
        val host = hostOf(endpoint) ?: return allowedHosts
        val normalized = allowedHosts.mapNotNull { normalizeHost(it) }.toMutableSet()
        if (enabled) {
            if (!isBuiltInHost(host)) normalized.add(host)
        } else {
            normalized.remove(host)
        }
        return normalized
    }
}
