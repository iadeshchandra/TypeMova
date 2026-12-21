// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pure-JVM tests for the encrypted backup format. The fixed vector was
 * produced by the independent Python mirror
 * (docs/security/tests/backup_crypto_mirror_test.py, `cryptography`
 * library), so decrypting it here proves the Kotlin implementation
 * matches a second implementation byte for byte.
 */
class BackupCryptoTest {

    private val passphrase = "correct horse battery staple".toCharArray()
    private val plain = "PK\u0003\u0004 fake-zip payload বাংলা".repeat(40)
        .toByteArray(Charsets.UTF_8)

    // Low iteration count for test speed; the format is identical.
    private fun encryptFast(data: ByteArray = plain, pass: CharArray = passphrase) =
        BackupCrypto.encrypt(data, pass, iterations = 1_000)

    @Test fun `round trip`() {
        assertContentEquals(plain, BackupCrypto.decrypt(encryptFast(), passphrase))
    }

    @Test fun `empty plaintext round trip`() {
        val blob = BackupCrypto.encrypt(ByteArray(0), passphrase, iterations = 1_000)
        assertContentEquals(ByteArray(0), BackupCrypto.decrypt(blob, passphrase))
    }

    @Test fun `bangla passphrase round trip`() {
        val pass = "আমার গোপন বাক্য ১২৩".toCharArray()
        assertContentEquals(plain, BackupCrypto.decrypt(encryptFast(pass = pass), pass))
    }

    @Test fun `header layout and overhead`() {
        val blob = encryptFast()
        assertTrue(BackupCrypto.isEncrypted(blob))
        assertEquals(1, blob[7].toInt()) // version
        assertEquals(1, blob[8].toInt()) // KDF id
        // 43-byte header (7 magic + 1 + 1 + 4 iterations + 1 + 16 salt + 1 + 12 IV)
        // plus the 16-byte GCM tag
        assertEquals(plain.size + 43 + 16, blob.size)
    }

    @Test fun `plain zip is not detected as encrypted`() {
        assertFalse(BackupCrypto.isEncrypted(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0, 0)))
        assertFalse(BackupCrypto.isEncrypted(ByteArray(0)))
    }

    @Test fun `random salt and IV make each encryption different`() {
        assertFalse(encryptFast().contentEquals(encryptFast()))
    }

    @Test fun `wrong passphrase is rejected honestly`() {
        val blob = encryptFast()
        assertFailsWith<BackupCrypto.WrongPassphraseException> {
            BackupCrypto.decrypt(blob, "wrong passphrase".toCharArray())
        }
    }

    @Test fun `tampering is rejected`() {
        val blob = encryptFast()
        // tag, ciphertext, iterations (AAD), salt, IV
        for (index in listOf(blob.size - 1, 50, 12, 20, 35)) {
            val tampered = blob.copyOf()
            tampered[index] = (tampered[index].toInt() xor 1).toByte()
            assertFailsWith<BackupCrypto.WrongPassphraseException>(
                "tamper at $index must fail authentication"
            ) { BackupCrypto.decrypt(tampered, passphrase) }
        }
    }

    @Test fun `malformed files are format errors, not crashes`() {
        assertFailsWith<BackupCrypto.BackupFormatException> {
            BackupCrypto.decrypt("PK\u0003\u0004".toByteArray() + ByteArray(100), passphrase)
        }
        val blob = encryptFast()
        assertFailsWith<BackupCrypto.BackupFormatException> {
            BackupCrypto.decrypt(blob.copyOf(20), passphrase) // truncated header
        }
        assertFailsWith<BackupCrypto.BackupFormatException> {
            BackupCrypto.decrypt(blob.copyOf(50), passphrase) // truncated tag
        }
        val futureVersion = blob.copyOf().also { it[7] = 99 }
        assertFailsWith<BackupCrypto.BackupFormatException> {
            BackupCrypto.decrypt(futureVersion, passphrase)
        }
        val unknownKdf = blob.copyOf().also { it[8] = 99 }
        assertFailsWith<BackupCrypto.BackupFormatException> {
            BackupCrypto.decrypt(unknownKdf, passphrase)
        }
    }

    @Test fun `iteration count DoS header is rejected before deriving`() {
        val blob = encryptFast()
        // claim ~4 billion iterations
        blob[9] = 0xEE.toByte(); blob[10] = 0x6B; blob[11] = 0x28; blob[12] = 0x00
        assertFailsWith<BackupCrypto.BackupFormatException> {
            BackupCrypto.decrypt(blob, passphrase)
        }
    }

    @Test fun `empty passphrase is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            BackupCrypto.encrypt(plain, CharArray(0), iterations = 1_000)
        }
    }

    @Test fun `streaming round trip matches whole-array format`() {
        val out = ByteArrayOutputStream()
        BackupCrypto.encryptingStream(out, passphrase, iterations = 1_000).use {
            it.write(plain)
        }
        val blob = out.toByteArray()
        assertTrue(BackupCrypto.isEncrypted(blob))
        // readable by the whole-array API...
        assertContentEquals(plain, BackupCrypto.decrypt(blob, passphrase))
        // ...and by the streaming API
        val restored = BackupCrypto.decryptingStream(ByteArrayInputStream(blob), passphrase)
            .use { it.readBytes() }
        assertContentEquals(plain, restored)
    }

    @Test fun `streaming wrong passphrase fails when drained`() {
        val blob = encryptFast()
        val stream = BackupCrypto.decryptingStream(
            ByteArrayInputStream(blob), "wrong passphrase".toCharArray()
        )
        val failure = assertFailsWith<Exception> { stream.use { it.readBytes() } }
        assertTrue(
            BackupCrypto.isAuthFailure(failure),
            "expected auth failure in cause chain, got $failure"
        )
    }

    @Test fun `pbkdf2 matches RFC 7914 vectors`() {
        // P="password", S="salt", dkLen=32
        fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            hex(BackupCrypto.deriveKey("password".toCharArray(), "salt".toByteArray(), 1))
        )
        assertEquals(
            "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a",
            hex(BackupCrypto.deriveKey("password".toCharArray(), "salt".toByteArray(), 4096))
        )
    }

    @Test fun `decrypts the python mirror vector`() {
        // Produced by docs/security/tests/backup_crypto_mirror_test.py:
        // passphrase "vector-passphrase-1", iterations 1000,
        // salt 00..0f, IV 00..0b.
        val blob = (
            "544d4f5641424b0101000003e810000102030405060708090a0b0c0d0e0f" +
                "0c000102030405060708090a0b6ff90e5708031d385edf6d51b562d1de" +
                "540adb4ce2f3665245888f47fd55ff0118dfc1c68c9165acb8ab18f0d5" +
                "ddb96dadaa120baea9d141406e7f1970a8eb"
            ).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertContentEquals(
            "TypeMova encrypted backup cross-language vector".toByteArray(Charsets.UTF_8),
            BackupCrypto.decrypt(blob, "vector-passphrase-1".toCharArray())
        )
        // and re-encrypting with the same parameters reproduces it exactly
        assertContentEquals(
            blob,
            BackupCrypto.encryptWithParams(
                "TypeMova encrypted backup cross-language vector".toByteArray(Charsets.UTF_8),
                "vector-passphrase-1".toCharArray(),
                iterations = 1_000,
                salt = ByteArray(16) { it.toByte() },
                iv = ByteArray(12) { it.toByte() }
            )
        )
    }
}
