package com.wenwen.wardrobe.crypto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.Signature
import kotlin.random.Random

/**
 * Vectors for the bundled verifier (Issue #603). Positive vectors
 * are RFC 8032 section 7.1 TEST 1/2/3 verbatim; negatives cover
 * tampering, S+L malleability and small-order points; the
 * differential test signs with the JDK provider (test host only)
 * and requires acceptance, the direction that must never break
 * for honestly produced signatures.
 */
class Ed25519VerifyTest {

    private fun hex(text: String): ByteArray =
        ByteArray(text.length / 2) { i ->
            text.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }

    private val rfcVectors = listOf(
        Triple(
            "d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a",
            "",
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155" +
                "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b",
        ),
        Triple(
            "3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c",
            "72",
            "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da" +
                "085ac1e43e48e48964290a11812e1c408d83d1a64dc84643d43e368b541db32c05",
        ),
        Triple(
            "fc51cd8e6218a1a38da47ed00230f0580816ed13ba3303ac5deb911548908025",
            "af82",
            "6291d657deec24024827e69c3abe01a30ce548a284743a445e3680d7db5ac3ac" +
                "18ff9b538d16f290ae67f760984dc6594a7c15e9716ed28dc027beceea1ec40a0a",
        ),
    )

    @Test fun rfc8032VectorsVerify() {
        for ((key, message, signature) in rfcVectors) {
            assertTrue(Ed25519Verify.verify(hex(key), hex(message), hex(signature)))
        }
    }

    @Test fun tamperingIsRejected() {
        val (key, message, signature) = rfcVectors[1]
        val flippedMessage = hex(message).also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertFalse(Ed25519Verify.verify(hex(key), flippedMessage, hex(signature)))
        val flippedSignature = hex(signature).also { it[10] = (it[10].toInt() xor 1).toByte() }
        assertFalse(Ed25519Verify.verify(hex(key), hex(message), flippedSignature))
        assertFalse(
            Ed25519Verify.verify(hex(rfcVectors[0].first), hex(message), hex(signature)),
        )
    }

    @Test fun sPlusLIsRejected() {
        val (key, message, signature) = rfcVectors[0]
        val l = BigInteger.ONE.shiftLeft(252)
            .add(BigInteger("27742317777372353535851937790883648493"))
        val sig = hex(signature)
        var s = BigInteger.ZERO
        for (i in 63 downTo 32) {
            s = s.shiftLeft(8).add(BigInteger.valueOf(sig[i].toLong() and 0xff))
        }
        var malleable = s.add(l)
        for (i in 32 until 64) {
            sig[i] = malleable.and(BigInteger.valueOf(0xff)).toByte()
            malleable = malleable.shiftRight(8)
        }
        assertFalse(Ed25519Verify.verify(hex(key), hex(message), sig))
    }

    @Test fun smallOrderKeyAndRRejected() {
        val identity = hex(
            "0100000000000000000000000000000000000000000000000000000000000000",
        )
        val (_, message, signature) = rfcVectors[0]
        assertFalse(Ed25519Verify.verify(identity, hex(message), hex(signature)))
        val sigWithIdentityR = identity + hex(signature).copyOfRange(32, 64)
        assertFalse(
            Ed25519Verify.verify(hex(rfcVectors[0].first), hex(message), sigWithIdentityR),
        )
    }

    @Test fun malformedLengthsRejected() {
        assertFalse(Ed25519Verify.verify(ByteArray(31), ByteArray(0), ByteArray(64)))
        assertFalse(Ed25519Verify.verify(ByteArray(32), ByteArray(0), ByteArray(63)))
    }

    @Test fun spkiExtractionRequiresExactShape() {
        val raw = ByteArray(32) { it.toByte() }
        val spki = byteArrayOf(
            0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
        ) + raw
        assertTrue(Ed25519Verify.rawPublicKeyFromSpki(spki)!!.contentEquals(raw))
        assertNull(Ed25519Verify.rawPublicKeyFromSpki(raw))
        val wrongPrefix = spki.copyOf().also { it[8] = 0x71 }
        assertNull(Ed25519Verify.rawPublicKeyFromSpki(wrongPrefix))
    }

    @Test fun jdkSignedMessagesVerify() {
        val random = Random(603645)
        repeat(20) {
            val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
            val message = ByteArray(random.nextInt(0, 300)) { random.nextInt(256).toByte() }
            val signature = Signature.getInstance("Ed25519").run {
                initSign(pair.private)
                update(message)
                sign()
            }
            val rawKey = Ed25519Verify.rawPublicKeyFromSpki(pair.public.encoded)
            assertTrue(rawKey != null)
            assertTrue(Ed25519Verify.verify(rawKey!!, message, signature))
        }
    }
}
