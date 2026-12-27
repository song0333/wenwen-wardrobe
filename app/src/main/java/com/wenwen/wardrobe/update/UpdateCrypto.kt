package com.wenwen.wardrobe.update

import com.wenwen.wardrobe.crypto.Ed25519Verify
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64

object UpdateCrypto {
    fun verifyManifestSignature(
        manifestBytes: ByteArray,
        signatureBase64: String,
        publicKeySpkiBase64: String = UpdateChannelConfig.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
    ): Boolean = runCatching {
        // Bundled verification (Issue #603): same adjudicator as
        // try-on config import, no OEM provider dependence.
        val spki = Base64.getDecoder().decode(publicKeySpkiBase64)
        val rawKey = Ed25519Verify.rawPublicKeyFromSpki(spki) ?: return false
        val signatureBytes = Base64.getDecoder().decode(signatureBase64.trim())
        Ed25519Verify.verify(rawKey, manifestBytes, signatureBytes)
    }.getOrDefault(false)

    fun sha256(file: File): String = file.inputStream().use(::sha256)

    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
