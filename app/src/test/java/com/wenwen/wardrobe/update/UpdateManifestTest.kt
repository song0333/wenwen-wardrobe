package com.wenwen.wardrobe.update

import java.io.ByteArrayInputStream
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdateManifestTest {
    private fun manifestJson(
        packageName: String = UpdateChannelConfig.PACKAGE_NAME,
        channel: String = "test",
        versionCode: Long = 10051,
        apkUrl: String =
            "https://github.com/song0333/wenwen-wardrobe-updates/releases/download/" +
                "v0.1.0-test.5/wenwen-wardrobe-v0.1.0-test.5.apk",
    ): ByteArray = """
        {
          "schemaVersion": 1,
          "packageName": "$packageName",
          "channel": "$channel",
          "versionName": "0.1.0-test.5",
          "versionCode": $versionCode,
          "minSdk": 33,
          "apkUrl": "$apkUrl",
          "apkSize": 123456,
          "sha256": "${"a".repeat(64)}",
          "releaseNotes": "更新说明",
          "publishedAt": "2026-12-17T10:00:00Z",
          "mandatory": false
        }
    """.trimIndent().toByteArray()

    @Test
    fun parseValidateAndCompareVersion() {
        val manifest = UpdateManifest.parse(manifestJson())
        manifest.validate(UpdateChannelConfig.PACKAGE_NAME, UpdateChannel.Test, 33)
        assertEquals("0.1.0-test.5", manifest.versionName)
        assertTrue(manifest.isNewerThan(10041))
        assertFalse(manifest.isNewerThan(10051))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectWrongPackage() {
        UpdateManifest.parse(manifestJson(packageName = "com.example.other"))
            .validate(UpdateChannelConfig.PACKAGE_NAME, UpdateChannel.Test, 33)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectWrongChannel() {
        UpdateManifest.parse(manifestJson())
            .validate(UpdateChannelConfig.PACKAGE_NAME, UpdateChannel.Stable, 33)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectOutsideApkUrl() {
        UpdateManifest.parse(
            manifestJson(apkUrl = "https://example.com/wenwen-wardrobe.apk"),
        ).validate(UpdateChannelConfig.PACKAGE_NAME, UpdateChannel.Test, 33)
    }

    @Test
    fun verifyEd25519SignatureAndRejectTampering() {
        val keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val bytes = manifestJson()
        val signature = Signature.getInstance("Ed25519").run {
            initSign(keyPair.private)
            update(bytes)
            Base64.getEncoder().encodeToString(sign())
        }
        val publicKey = Base64.getEncoder().encodeToString(keyPair.public.encoded)
        assertTrue(UpdateCrypto.verifyManifestSignature(bytes, signature, publicKey))
        assertFalse(
            UpdateCrypto.verifyManifestSignature(
                bytes + byteArrayOf(1),
                signature,
                publicKey,
            ),
        )
    }

    @Test
    fun sha256MatchesKnownValue() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            UpdateCrypto.sha256(ByteArrayInputStream("abc".toByteArray())),
        )
    }
}
