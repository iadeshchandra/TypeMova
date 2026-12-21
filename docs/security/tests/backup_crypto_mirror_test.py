#!/usr/bin/env python3
"""Mirror test for TypeMova encrypted backup format v1 (queue 3, H3).

Re-implements the exact format of
app/src/main/java/app/typemova/keyboard/backup/BackupCrypto.kt in Python
(AES-256-GCM + PBKDF2-HMAC-SHA256, header as AAD) and checks:
  1. PBKDF2 against the RFC 7914 test vectors.
  2. AES-GCM against a NIST-style known vector (zero key/IV/plaintext).
  3. Full-format round-trip, wrong passphrase, tamper (ciphertext, tag,
     header/iterations), truncation, bad magic/version, iteration cap.
  4. Emits the fixed cross-language vector that BackupCryptoTest.kt
     embeds, so CI proves Kotlin decrypts what this mirror encrypts.

Requires: pip install cryptography   (verified with 51.0.1)
Run:      python3 backup_crypto_mirror_test.py
Exit 0 = all checks passed. Prints real counts, no silent skips.
"""
import hashlib
import os
import struct
import sys

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

MAGIC = b"TMOVABK"
VERSION = 1
KDF_PBKDF2_HMAC_SHA256 = 1
DEFAULT_ITERATIONS = 600_000
MAX_ITERATIONS = 5_000_000
SALT_LEN = 16
IV_LEN = 12

passed = failed = 0


def check(name, cond):
    global passed, failed
    if cond:
        passed += 1
        print(f"  ok   {name}")
    else:
        failed += 1
        print(f"  FAIL {name}")


def derive(passphrase: str, salt: bytes, iterations: int) -> bytes:
    return hashlib.pbkdf2_hmac(
        "sha256", passphrase.encode("utf-8"), salt, iterations, dklen=32
    )


def build_header(iterations: int, salt: bytes, iv: bytes) -> bytes:
    return (
        MAGIC
        + bytes([VERSION, KDF_PBKDF2_HMAC_SHA256])
        + struct.pack(">I", iterations)
        + bytes([len(salt)])
        + salt
        + bytes([len(iv)])
        + iv
    )


def encrypt(plain: bytes, passphrase: str, iterations=DEFAULT_ITERATIONS,
            salt=None, iv=None) -> bytes:
    salt = salt if salt is not None else os.urandom(SALT_LEN)
    iv = iv if iv is not None else os.urandom(IV_LEN)
    header = build_header(iterations, salt, iv)
    key = derive(passphrase, salt, iterations)
    return header + AESGCM(key).encrypt(iv, plain, header)


def parse_header(data: bytes):
    if not data.startswith(MAGIC):
        raise ValueError("not an encrypted TypeMova backup")
    pos = len(MAGIC)
    version, kdf = data[pos], data[pos + 1]
    pos += 2
    if version != VERSION:
        raise ValueError(f"unsupported version {version}")
    if kdf != KDF_PBKDF2_HMAC_SHA256:
        raise ValueError(f"unsupported kdf {kdf}")
    (iterations,) = struct.unpack(">I", data[pos:pos + 4])
    pos += 4
    if not (1 <= iterations <= MAX_ITERATIONS):
        raise ValueError("unacceptable iteration count")
    salt_len = data[pos]
    pos += 1
    if not (8 <= salt_len <= 64):
        raise ValueError("unacceptable salt length")
    salt = data[pos:pos + salt_len]
    pos += salt_len
    iv_len = data[pos]
    pos += 1
    if not (12 <= iv_len <= 16):
        raise ValueError("unacceptable IV length")
    iv = data[pos:pos + iv_len]
    pos += iv_len
    if len(data) < pos + 16:
        raise ValueError("truncated")
    return iterations, salt, iv, pos


def decrypt(data: bytes, passphrase: str) -> bytes:
    iterations, salt, iv, header_len = parse_header(data)
    key = derive(passphrase, salt, iterations)
    return AESGCM(key).decrypt(iv, data[header_len:], data[:header_len])


def expect_auth_fail(name, data, passphrase):
    try:
        decrypt(data, passphrase)
        check(name, False)
    except InvalidTag:
        check(name, True)


def expect_format_fail(name, data, passphrase="x"):
    try:
        decrypt(data, passphrase)
        check(name, False)
    except (ValueError, IndexError, struct.error):
        check(name, True)


def main():
    print("PBKDF2-HMAC-SHA256 RFC 7914 vectors")
    # P="password", S="salt", dkLen=32 (first 32 bytes of the RFC vectors)
    check("c=1", hashlib.pbkdf2_hmac("sha256", b"password", b"salt", 1, 32).hex()
          == "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b")
    check("c=2", hashlib.pbkdf2_hmac("sha256", b"password", b"salt", 2, 32).hex()
          == "ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43")
    check("c=4096", hashlib.pbkdf2_hmac("sha256", b"password", b"salt", 4096, 32).hex()
          == "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a")

    print("AES-256-GCM known vector (zero key/IV, 16 zero bytes, no AAD)")
    ct = AESGCM(bytes(32)).encrypt(bytes(12), bytes(16), None)
    check("ciphertext+tag", ct.hex()
          == "cea7403d4d606b6e074ec5d3baf39d18"
             "d0d1c8a799996bf0265b98b5d48ab919")

    print("Full format v1")
    plain = b"PK\x03\x04 fake-zip payload \xe0\xa6\xac\xe0\xa6\xbe\xe0\xa6\x82\xe0\xa6\xb2\xe0\xa6\xbe" * 40
    # Low iteration count for test speed; format identical.
    blob = encrypt(plain, "correct horse battery staple", iterations=1000)
    check("magic+version+kdf", blob[:9] == MAGIC + bytes([1, 1]))
    check("header length 43", parse_header(blob)[3] == 43)
    check("overhead = header 43 + tag 16", len(blob) == len(plain) + 59)
    check("round-trip", decrypt(blob, "correct horse battery staple") == plain)
    check("empty plaintext round-trip",
          decrypt(encrypt(b"", "pw123456", iterations=1000), "pw123456") == b"")
    check("Bangla passphrase round-trip",
          decrypt(encrypt(plain, "আমার গোপন বাক্য ১২৩", iterations=1000),
                  "আমার গোপন বাক্য ১২৩") == plain)
    check("random salt/IV: same input encrypts differently",
          encrypt(plain, "pw123456", iterations=1000)
          != encrypt(plain, "pw123456", iterations=1000))
    expect_auth_fail("wrong passphrase rejected", blob, "wrong passphrase")
    expect_auth_fail("empty passphrase rejected", blob, "")

    tampered = bytearray(blob); tampered[-1] ^= 1
    expect_auth_fail("tampered tag rejected", bytes(tampered), "correct horse battery staple")
    tampered = bytearray(blob); tampered[50] ^= 1
    expect_auth_fail("tampered ciphertext rejected", bytes(tampered), "correct horse battery staple")
    tampered = bytearray(blob); tampered[12] ^= 1  # iterations low byte -> AAD mismatch
    expect_auth_fail("tampered iterations rejected (AAD)", bytes(tampered), "correct horse battery staple")
    tampered = bytearray(blob); tampered[20] ^= 1  # salt byte
    expect_auth_fail("tampered salt rejected", bytes(tampered), "correct horse battery staple")
    tampered = bytearray(blob); tampered[35] ^= 1  # IV byte
    expect_auth_fail("tampered IV rejected", bytes(tampered), "correct horse battery staple")

    expect_format_fail("plain ZIP not accepted as encrypted", b"PK\x03\x04" + bytes(100))
    expect_format_fail("truncated header rejected", blob[:20])
    expect_format_fail("truncated tag rejected", blob[:50])
    bad = bytearray(blob); bad[7] = 99
    expect_format_fail("future version rejected", bytes(bad), "correct horse battery staple")
    bad = bytearray(blob); bad[8] = 99
    expect_format_fail("unknown KDF rejected", bytes(bad), "correct horse battery staple")
    dos = build_header(4_000_000_000, bytes(16), bytes(12)) + bytes(32)
    expect_format_fail("iteration-count DoS header rejected", dos)

    print("Default-strength derivation timing (informational)")
    import time
    t0 = time.time()
    derive("timing passphrase", os.urandom(16), DEFAULT_ITERATIONS)
    print(f"  PBKDF2 {DEFAULT_ITERATIONS} iterations on this machine: "
          f"{time.time() - t0:.2f}s (phone will differ; device unverified)")

    print("Cross-language vector for BackupCryptoTest.kt")
    vec_plain = b"TypeMova encrypted backup cross-language vector"
    vec = encrypt(vec_plain, "vector-passphrase-1", iterations=1000,
                  salt=bytes(range(16)), iv=bytes(range(12)))
    print(f"  plaintext : {vec_plain!r}")
    print(f"  passphrase: 'vector-passphrase-1'  iterations=1000 "
          f"salt=00..0f iv=00..0b")
    print(f"  blob hex  : {vec.hex()}")
    check("vector self-decrypts", decrypt(vec, "vector-passphrase-1") == vec_plain)

    print(f"\n{passed} passed, {failed} failed")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
