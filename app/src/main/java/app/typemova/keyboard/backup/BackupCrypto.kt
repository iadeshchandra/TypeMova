// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.backup

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Optional passphrase encryption for the one-file backup
 * (security audit 2026-12-21, H3 / fix queue 3).
 *
 * Pure Kotlin + javax.crypto, no Android imports, so it is unit-testable on
 * the JVM and identical in both flavours. The passphrase is never stored,
 * logged, or included in any exception message; callers own wiping the
 * [CharArray] they pass in.
 *
 * File format v1 (all integers big-endian):
 * ```
 * offset size field
 * 0      7    magic "TMOVABK"
 * 7      1    format version = 1
 * 8      1    KDF id = 1 (PBKDF2-HMAC-SHA256)
 * 9      4    PBKDF2 iterations (uint32)
 * 13     1    salt length (16 when written by this version)
 * 14     N    salt (random per file)
 * 14+N   1    IV length (12 when written by this version)
 * 15+N   M    IV / GCM nonce (random per file)
 * 15+N+M ..   AES-256-GCM ciphertext, ending with the 16-byte GCM tag
 * ```
 * The whole header is the GCM additional authenticated data (AAD), so
 * tampering with the version, KDF parameters, salt or IV fails
 * authentication instead of silently changing how the file is read.
 *
 * Key derivation is PBKDF2-HMAC-SHA256 implemented directly on [Mac]
 * rather than `SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")`:
 * that algorithm name only exists from Android API 26, this app supports
 * API 23, and the JCA `PBEKeySpec` char-to-byte conversion is not UTF-8.
 * Here the passphrase is encoded as UTF-8 explicitly, so Bangla/Hindi
 * passphrases derive the same key everywhere (and in the Python mirror
 * test in docs/security/tests/).
 *
 * Argon2 was checked and is NOT available: no Argon2/BouncyCastle/Tink
 * dependency exists in the build, and adding a native/heavy dependency
 * for this was not done silently. PBKDF2 at [DEFAULT_ITERATIONS] is the
 * OWASP-recommended count for HMAC-SHA256 (2023 guidance).
 */
object BackupCrypto {

    /** OWASP 2023 recommendation for PBKDF2-HMAC-SHA256. */
    const val DEFAULT_ITERATIONS = 600_000

    /**
     * Upper bound accepted when reading a file. The header is
     * attacker-controlled until the GCM tag verifies, so without a cap a
     * crafted file could claim billions of iterations and hang restore.
     */
    const val MAX_ITERATIONS = 5_000_000

    /** UI-level minimum; the core only rejects an empty passphrase. */
    const val MIN_PASSPHRASE_LENGTH = 8

    const val FILE_EXTENSION = "tmbackup"
    const val MIME_TYPE = "application/octet-stream"

    private val MAGIC = "TMOVABK".toByteArray(StandardCharsets.US_ASCII)
    private const val VERSION: Byte = 1
    private const val KDF_PBKDF2_HMAC_SHA256: Byte = 1
    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val KEY_LENGTH_BYTES = 32 // AES-256
    private const val GCM_TAG_BITS = 128

    /** The file is not a well-formed encrypted backup (or uses a newer format). */
    class BackupFormatException(message: String) : Exception(message)

    /**
     * Authentication failed. This means the passphrase is wrong OR the
     * file was changed/damaged — GCM cannot tell those apart, and the UI
     * must say so honestly instead of claiming only "wrong passphrase".
     */
    class WrongPassphraseException : Exception("wrong passphrase or damaged backup file")

    /** True if [prefix] (at least the first 7 bytes of a file) is our magic. */
    fun isEncrypted(prefix: ByteArray): Boolean =
        prefix.size >= MAGIC.size && MAGIC.indices.all { prefix[it] == MAGIC[it] }

    // ------------------------------------------------------------------
    // Whole-array API (tests, small payloads)
    // ------------------------------------------------------------------

    fun encrypt(
        plain: ByteArray,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom()
    ): ByteArray {
        val salt = ByteArray(SALT_LENGTH).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LENGTH).also { random.nextBytes(it) }
        return encryptWithParams(plain, passphrase, iterations, salt, iv)
    }

    /** Deterministic variant for tests / cross-language vectors. */
    internal fun encryptWithParams(
        plain: ByteArray,
        passphrase: CharArray,
        iterations: Int,
        salt: ByteArray,
        iv: ByteArray
    ): ByteArray {
        val header = buildHeader(iterations, salt, iv)
        val cipher = cipher(Cipher.ENCRYPT_MODE, passphrase, iterations, salt, iv, header)
        return header + cipher.doFinal(plain)
    }

    fun decrypt(data: ByteArray, passphrase: CharArray): ByteArray {
        val header = parseHeader(data)
        if (data.size < header.headerLength + GCM_TAG_BITS / 8) {
            throw BackupFormatException("encrypted backup is truncated")
        }
        val cipher = cipher(
            Cipher.DECRYPT_MODE, passphrase, header.iterations,
            header.salt, header.iv, data.copyOfRange(0, header.headerLength)
        )
        return try {
            cipher.doFinal(data, header.headerLength, data.size - header.headerLength)
        } catch (e: AEADBadTagException) {
            throw WrongPassphraseException()
        } catch (e: BadPaddingException) {
            throw WrongPassphraseException()
        }
    }

    // ------------------------------------------------------------------
    // Streaming API (the real backup/restore path: the ZIP is never held
    // whole in memory, and no decrypted temp file touches storage)
    // ------------------------------------------------------------------

    /**
     * Writes the header to [out] and returns a stream to write the plain
     * backup ZIP into. The caller MUST close the returned stream (closing
     * a ZipOutputStream wrapped around it does this) so the GCM tag is
     * written; an unclosed stream produces an unreadable file.
     */
    fun encryptingStream(
        out: OutputStream,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom()
    ): OutputStream {
        val salt = ByteArray(SALT_LENGTH).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LENGTH).also { random.nextBytes(it) }
        val header = buildHeader(iterations, salt, iv)
        out.write(header)
        out.flush()
        return CipherOutputStream(
            out, cipher(Cipher.ENCRYPT_MODE, passphrase, iterations, salt, iv, header)
        )
    }

    /**
     * Reads and validates the header from [input] and returns a stream of
     * decrypted bytes. The GCM tag is only verified when the stream is
     * read to the end, so the caller MUST drain it fully before trusting
     * or acting on any of the plaintext (the restore flow's first pass
     * does exactly this). On authentication failure the read throws an
     * [java.io.IOException] whose cause chain contains
     * [AEADBadTagException]/[BadPaddingException] — see [isAuthFailure].
     */
    fun decryptingStream(input: InputStream, passphrase: CharArray): InputStream {
        // Header is at most 7+1+1+4+1+64+1+16 = 95 bytes; read byte-wise
        // through the length fields so no ciphertext byte is consumed.
        val head = ByteArrayOutputStream()
        fun readByte(): Int {
            val b = input.read()
            if (b < 0) throw BackupFormatException("encrypted backup is truncated")
            head.write(b)
            return b
        }
        fun readFully(n: Int): ByteArray {
            val buf = ByteArray(n)
            var off = 0
            while (off < n) {
                val read = input.read(buf, off, n - off)
                if (read < 0) throw BackupFormatException("encrypted backup is truncated")
                off += read
            }
            head.write(buf)
            return buf
        }
        val magic = readFully(MAGIC.size)
        if (!isEncrypted(magic)) throw BackupFormatException("not an encrypted TypeMova backup")
        val version = readByte().toByte()
        if (version != VERSION) {
            throw BackupFormatException("unsupported encrypted backup version: $version")
        }
        val kdf = readByte().toByte()
        if (kdf != KDF_PBKDF2_HMAC_SHA256) {
            throw BackupFormatException("unsupported backup key derivation: $kdf")
        }
        val iterBytes = readFully(4)
        val iterations = ByteBuffer.wrap(iterBytes).int
        if (iterations < 1 || iterations > MAX_ITERATIONS) {
            throw BackupFormatException("unacceptable iteration count in backup header")
        }
        val saltLength = readByte()
        if (saltLength < 8 || saltLength > 64) {
            throw BackupFormatException("unacceptable salt length in backup header")
        }
        val salt = readFully(saltLength)
        val ivLength = readByte()
        if (ivLength < 12 || ivLength > 16) {
            throw BackupFormatException("unacceptable IV length in backup header")
        }
        val iv = readFully(ivLength)
        val header = head.toByteArray()
        return CipherInputStream(
            input, cipher(Cipher.DECRYPT_MODE, passphrase, iterations, salt, iv, header)
        )
    }

    /** True if [t] or any cause is a GCM authentication failure. */
    fun isAuthFailure(t: Throwable): Boolean {
        var cur: Throwable? = t
        while (cur != null) {
            if (cur is WrongPassphraseException ||
                cur is AEADBadTagException ||
                cur is BadPaddingException
            ) return true
            cur = cur.cause
        }
        return false
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private class Header(
        val iterations: Int,
        val salt: ByteArray,
        val iv: ByteArray,
        val headerLength: Int
    )

    private fun buildHeader(iterations: Int, salt: ByteArray, iv: ByteArray): ByteArray {
        require(iterations in 1..MAX_ITERATIONS) { "iterations out of range" }
        require(salt.size in 8..64) { "salt length out of range" }
        require(iv.size in 12..16) { "IV length out of range" }
        val out = ByteArrayOutputStream()
        out.write(MAGIC)
        out.write(VERSION.toInt())
        out.write(KDF_PBKDF2_HMAC_SHA256.toInt())
        out.write(ByteBuffer.allocate(4).putInt(iterations).array())
        out.write(salt.size)
        out.write(salt)
        out.write(iv.size)
        out.write(iv)
        return out.toByteArray()
    }

    private fun parseHeader(data: ByteArray): Header {
        if (!isEncrypted(data)) throw BackupFormatException("not an encrypted TypeMova backup")
        if (data.size < MAGIC.size + 2 + 4 + 1) {
            throw BackupFormatException("encrypted backup is truncated")
        }
        var pos = MAGIC.size
        val version = data[pos++]
        if (version != VERSION) {
            throw BackupFormatException("unsupported encrypted backup version: $version")
        }
        val kdf = data[pos++]
        if (kdf != KDF_PBKDF2_HMAC_SHA256) {
            throw BackupFormatException("unsupported backup key derivation: $kdf")
        }
        val iterations = ByteBuffer.wrap(data, pos, 4).int
        pos += 4
        if (iterations < 1 || iterations > MAX_ITERATIONS) {
            throw BackupFormatException("unacceptable iteration count in backup header")
        }
        val saltLength = data[pos++].toInt() and 0xFF
        if (saltLength < 8 || saltLength > 64) {
            throw BackupFormatException("unacceptable salt length in backup header")
        }
        if (data.size < pos + saltLength + 1) {
            throw BackupFormatException("encrypted backup is truncated")
        }
        val salt = data.copyOfRange(pos, pos + saltLength)
        pos += saltLength
        val ivLength = data[pos++].toInt() and 0xFF
        if (ivLength < 12 || ivLength > 16) {
            throw BackupFormatException("unacceptable IV length in backup header")
        }
        if (data.size < pos + ivLength) {
            throw BackupFormatException("encrypted backup is truncated")
        }
        val iv = data.copyOfRange(pos, pos + ivLength)
        pos += ivLength
        return Header(iterations, salt, iv, pos)
    }

    private fun cipher(
        mode: Int,
        passphrase: CharArray,
        iterations: Int,
        salt: ByteArray,
        iv: ByteArray,
        aad: ByteArray
    ): Cipher {
        val keyBytes = deriveKey(passphrase, salt, iterations)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(mode, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            return cipher
        } finally {
            keyBytes.fill(0)
        }
    }

    /** PBKDF2-HMAC-SHA256 (RFC 8018) over the UTF-8 passphrase bytes. */
    internal fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        require(passphrase.isNotEmpty()) { "passphrase must not be empty" }
        require(iterations >= 1) { "iterations must be positive" }
        val passwordBytes = utf8Bytes(passphrase)
        try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
            val hashLength = mac.macLength
            val blockCount = (KEY_LENGTH_BYTES + hashLength - 1) / hashLength
            val derived = ByteArray(KEY_LENGTH_BYTES)
            var offset = 0
            for (block in 1..blockCount) {
                mac.update(salt)
                mac.update(ByteBuffer.allocate(4).putInt(block).array())
                var u = mac.doFinal()
                val t = u.copyOf()
                repeat(iterations - 1) {
                    u = mac.doFinal(u)
                    for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
                }
                val take = minOf(hashLength, KEY_LENGTH_BYTES - offset)
                System.arraycopy(t, 0, derived, offset, take)
                offset += take
                t.fill(0)
                u.fill(0)
            }
            return derived
        } finally {
            passwordBytes.fill(0)
        }
    }

    /** UTF-8 without materialising an un-wipeable String copy. */
    private fun utf8Bytes(chars: CharArray): ByteArray {
        val buffer = StandardCharsets.UTF_8.encode(CharBuffer.wrap(chars))
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        if (buffer.hasArray()) buffer.array().fill(0)
        return bytes
    }
}
