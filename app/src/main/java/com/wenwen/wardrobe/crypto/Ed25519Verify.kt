package com.wenwen.wardrobe.crypto

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer

/**
 * Single adjudicator for Ed25519 verification (Issue #603, slice 0
 * of #645).
 *
 * Android documents Ed25519 for `Signature` (API 33+) but the
 * official `KeyFactory` algorithm table has no Ed25519 entry, so
 * `KeyFactory.getInstance("Ed25519")` only works when the OEM
 * provider happens to supply it. Where it does not, config import
 * and update-manifest verification both failed closed with a
 * misleading "untrusted" message. This wrapper uses the
 * BouncyCastle lightweight API directly (no JCA provider is
 * registered, so there is no provider-selection or platform-BC
 * interaction; minSdk 33 is past the API 31 platform BC removal),
 * and every device takes the same path.
 *
 * Verify only: there is deliberately no signing entry point here.
 */
object Ed25519Verify {

    private val SPKI_PREFIX = byteArrayOf(
        0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
    )

    /**
     * Extract the raw 32-byte public key from an X.509 SPKI encoding.
     * Returns null unless the input is exactly the 44-byte Ed25519
     * SPKI shape (fixed 12-byte prefix + raw key).
     */
    fun rawPublicKeyFromSpki(spki: ByteArray): ByteArray? {
        if (spki.size != SPKI_PREFIX.size + 32) return null
        for (i in SPKI_PREFIX.indices) {
            if (spki[i] != SPKI_PREFIX[i]) return null
        }
        return spki.copyOfRange(SPKI_PREFIX.size, spki.size)
    }

    /** Verify [signature] (64 bytes) over [message] for a raw key. */
    fun verify(
        publicKey: ByteArray,
        message: ByteArray,
        signature: ByteArray,
    ): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false
        return runCatching {
            val signer = Ed25519Signer()
            signer.init(false, Ed25519PublicKeyParameters(publicKey, 0))
            signer.update(message, 0, message.size)
            signer.verifySignature(signature)
        }.getOrDefault(false)
    }
}
