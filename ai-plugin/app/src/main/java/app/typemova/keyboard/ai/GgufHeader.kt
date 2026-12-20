// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

/**
 * Minimal GGUF header validation (pure JVM, unit-tested).
 * Layout: magic "GGUF" | u32 version | u64 tensor_count | u64 metadata_kv_count,
 * all little-endian. We validate identity + sanity only; llama.cpp owns the rest.
 */
data class GgufHeader(val version: Int, val tensorCount: Long, val metadataKvCount: Long)

object Gguf {
    const val HEADER_BYTES = 24
    val SUPPORTED_VERSIONS = 2..3

    fun parse(bytes: ByteArray): GgufHeader? {
        if (bytes.size < HEADER_BYTES) return null
        if (bytes[0] != 'G'.code.toByte() || bytes[1] != 'G'.code.toByte() ||
            bytes[2] != 'U'.code.toByte() || bytes[3] != 'F'.code.toByte()) return null
        val version = u32le(bytes, 4)
        if (version !in SUPPORTED_VERSIONS) return null
        val tensors = u64le(bytes, 8)
        val kv = u64le(bytes, 16)
        if (tensors <= 0 || kv < 0) return null
        return GgufHeader(version, tensors, kv)
    }

    private fun u32le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun u64le(b: ByteArray, off: Int): Long {
        var v = 0L
        for (i in 7 downTo 0) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        return v
    }
}

/** Size/RAM guardrails so a too-big model fails with words, not an OOM kill. */
object ModelGuard {
    enum class Verdict { OK, WARN_LARGE, REJECT_TOO_LARGE, REJECT_NO_STORAGE }

    /**
     * GGUF weights are memory-mapped, but the KV cache + activations are real RAM.
     * Rule of thumb: model file <=45% of total RAM is comfortable, 45-75% is
     * "works, may be slow / get killed in background", >75% is refused.
     */
    fun evaluate(modelBytes: Long, totalRamBytes: Long, freeStorageBytes: Long): Verdict {
        if (modelBytes <= 0) return Verdict.REJECT_TOO_LARGE
        if (freeStorageBytes < modelBytes + modelBytes / 10) return Verdict.REJECT_NO_STORAGE
        if (totalRamBytes <= 0) return Verdict.WARN_LARGE
        return when {
            modelBytes > totalRamBytes * 3 / 4 -> Verdict.REJECT_TOO_LARGE
            modelBytes > totalRamBytes * 45 / 100 -> Verdict.WARN_LARGE
            else -> Verdict.OK
        }
    }
}
