package com.wenwen.wardrobe.update

import java.io.File
import java.io.InputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

object UpdateCrypto {
    fun verifyManifestSignature(
        manifestBytes: ByteArray,
        signatureBase64: String,
        publicKeySpkiBase64: String = UpdateChannelConfig.MANIFEST_PUBLIC_KEY_SPKI_BASE64,
    ): Boolean = runCatching {
        val publicKeyBytes = Base64.getDecoder().decode(publicKeySpkiBase64)
        val publicKey = KeyFactory.getInstance("Ed25519")
            .generatePublic(X509EncodedKeySpec(publicKeyBytes))
        val signatureBytes = Base64.getDecoder().decode(signatureBase64.trim())
        Signature.getInstance("Ed25519").run {
            initVerify(publicKey)
            update(manifestBytes)
            verify(signatureBytes)
        }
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
