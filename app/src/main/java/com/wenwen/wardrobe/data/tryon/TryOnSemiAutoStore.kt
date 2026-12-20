package com.wenwen.wardrobe.data.tryon

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.SecureRandom
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 令牌加密接口。生产用 AndroidKeyStore，单测注入替身。 */
interface SecretCipher {
    fun encrypt(plain: String): String
    fun decrypt(cipherText: String): String?
}

/** AndroidKeyStore AES-GCM，密钥不出设备，密文存 App 私有目录。 */
class AndroidKeyStoreCipher(private val alias: String = "wenwen-tryon-queue-token") : SecretCipher {
    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    override fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(iv) + "." +
            Base64.getEncoder().encodeToString(body)
    }

    override fun decrypt(cipherText: String): String? = try {
        val parts = cipherText.split(".", limit = 2)
        if (parts.size != 2) {
            null
        } else {
            val iv = Base64.getDecoder().decode(parts[0])
            val body = Base64.getDecoder().decode(parts[1])
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(body), Charsets.UTF_8)
        }
    } catch (e: Exception) {
        null
    }
}

/** 一条半自动请求的本地远程状态，与手动队列记录同 id 对号，不改 Room。 */
data class TryOnRemoteRecord(
    val id: String,
    val state: TryOnRemoteState = TryOnRemoteState.LOCAL_PENDING,
    /** 结果已导入本机但 ack 还没确认，下次轮询补发，不重复导入。 */
    val ackPending: Boolean = false,
    val resultSha256: String? = null,
    /** 取消已本地生效但队列删除未确认，如实提示，不假装已删。 */
    val cancelUnconfirmed: Boolean = false,
    val failureReason: String? = null,
    val updatedAtMillis: Long = 0L,
    /** 首次上传内容哈希，重试必须同内容，避免同 id 不同哈希冲突。 */
    val contentHash: String? = null,
)

data class TryOnConsentRecord(
    val version: Int = 0,
    val consentedAtMillis: Long = 0L,
    val revokedAtMillis: Long = 0L,
) {
    /** 默认关闭；版本对上且同意晚于撤回才算已同意。 */
    val isConsented: Boolean
        get() = version == TryOnSemiAuto.CONSENT_VERSION &&
            consentedAtMillis > 0L && consentedAtMillis > revokedAtMillis
}

/**
 * 半自动队列本地存储（Issue #264/#265）：配置、同意、人物照、远程状态
 * 全在 App 私有目录 tryon-semi-auto/，令牌加密存，人物照可删。
 * 不写死生产地址和令牌，未配置时功能关闭，手动队列不受影响。
 */
class TryOnSemiAutoStore(
    val filesDir: File,
    private val cipher: SecretCipher = AndroidKeyStoreCipher(),
) {
    private val dir: File get() = File(filesDir, DIR)
    private val configFile: File get() = File(dir, "config.properties")
    private val consentFile: File get() = File(dir, "consent.properties")
    private val deviceIdFile: File get() = File(dir, "device-id.properties")
    private val recordsFile: File get() = File(dir, "remote-records.jsonl")
    val personPhotoFile: File get() = File(dir, "person-photo.jpg")

    @Synchronized
    fun loadConfig(): TryOnSemiAuto.Config {
        val props = readProps(configFile)
        val token = props["tokenEnc"]?.let { cipher.decrypt(it) } ?: ""
        return TryOnSemiAuto.Config(baseUrl = props["baseUrl"] ?: "", token = token)
    }

    @Synchronized
    fun saveConfig(config: TryOnSemiAuto.Config) {
        dir.mkdirs()
        val text = buildString {
            append("baseUrl=").append(TryOnSemiAuto.normalizedBaseUrl(config.baseUrl)).append('\n')
            if (config.token.isNotBlank()) {
                append("tokenEnc=").append(cipher.encrypt(config.token.trim())).append('\n')
            }
        }
        writeAtomic(configFile, text)
    }

    @Synchronized
    fun clearConfig() {
        configFile.delete()
    }

    @Synchronized
    fun loadConsent(): TryOnConsentRecord {
        val props = readProps(consentFile)
        return TryOnConsentRecord(
            version = props["version"]?.toIntOrNull() ?: 0,
            consentedAtMillis = props["consentedAt"]?.toLongOrNull() ?: 0L,
            revokedAtMillis = props["revokedAt"]?.toLongOrNull() ?: 0L,
        )
    }

    @Synchronized
    fun recordConsent(nowMillis: Long): TryOnConsentRecord {
        val next = TryOnConsentRecord(
            version = TryOnSemiAuto.CONSENT_VERSION,
            consentedAtMillis = nowMillis,
            revokedAtMillis = loadConsent().revokedAtMillis,
        )
        saveConsent(next)
        return next
    }

    @Synchronized
    fun recordRevoke(nowMillis: Long): TryOnConsentRecord {
        val current = loadConsent()
        val next = current.copy(revokedAtMillis = nowMillis)
        saveConsent(next)
        return next
    }

    private fun saveConsent(record: TryOnConsentRecord) {
        dir.mkdirs()
        writeAtomic(
            consentFile,
            "version=${record.version}\nconsentedAt=${record.consentedAtMillis}\n" +
                "revokedAt=${record.revokedAtMillis}\n",
        )
    }

    /**
     * 本机随机队列设备标识：首次用到时生成并存私有目录，不进备份包，
     * 换机恢复不继承（服务端标记与同意按旧设备哈希登记，新设备首次
     * 试穿按缺失补传）。它只是归属定位，服务端只存哈希，不是令牌，
     * 拿到它也取不了照片。清空数据不轮换它，否则待删标记会失去
     * 归属没法确认删除；卸载 App 即随私有目录消失。
     */
    @Synchronized
    fun deviceId(): String {
        val existing = readProps(deviceIdFile)["deviceId"].orEmpty()
        if (existing.matches(Regex("[A-Za-z0-9_-]{16,64}"))) return existing
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val generated = "dev_" + bytes.joinToString("") { "%02x".format(it) }
        dir.mkdirs()
        writeAtomic(deviceIdFile, "deviceId=$generated\n")
        return generated
    }

    fun hasPersonPhoto(): Boolean = personPhotoFile.isFile && personPhotoFile.length() > 0L

    /** 人物照来源：用户现选后压缩副本存私有目录，可更换可删除，不存相册原图。 */
    @Synchronized
    fun savePersonPhoto(jpegBytes: ByteArray) {
        dir.mkdirs()
        val tmp = File(dir, "person-photo.jpg.tmp")
        tmp.writeBytes(jpegBytes)
        if (!tmp.renameTo(personPhotoFile)) {
            personPhotoFile.delete()
            check(tmp.renameTo(personPhotoFile)) { "人物照保存失败" }
        }
    }

    @Synchronized
    fun deletePersonPhoto(): Boolean = !personPhotoFile.exists() || personPhotoFile.delete()

    @Synchronized
    fun loadRecords(): List<TryOnRemoteRecord> {
        if (!recordsFile.exists()) return emptyList()
        val text = try {
            recordsFile.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            return emptyList()
        }
        return text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            .mapNotNull { decodeRecord(it) }.toList()
    }

    @Synchronized
    fun upsertRecord(record: TryOnRemoteRecord): List<TryOnRemoteRecord> {
        val current = loadRecords().toMutableList()
        val index = current.indexOfFirst { it.id == record.id }
        if (index >= 0) current[index] = record else current.add(record)
        dir.mkdirs()
        writeAtomic(recordsFile, current.joinToString("\n") { encodeRecord(it) } + "\n")
        return current
    }

    fun recordFor(id: String): TryOnRemoteRecord? = loadRecords().firstOrNull { it.id == id }

    private fun encodeRecord(record: TryOnRemoteRecord): String = buildString {
        append("{\"id\":").append(TryOnSemiAuto.jsonQuote(record.id))
        append(",\"state\":").append(TryOnSemiAuto.jsonQuote(record.state.wireName))
        append(",\"ackPending\":").append(record.ackPending)
        append(",\"resultSha256\":")
            .append(record.resultSha256?.let { TryOnSemiAuto.jsonQuote(it) } ?: "null")
        append(",\"cancelUnconfirmed\":").append(record.cancelUnconfirmed)
        append(",\"failureReason\":")
            .append(record.failureReason?.let { TryOnSemiAuto.jsonQuote(it) } ?: "null")
        append(",\"updatedAtMillis\":").append(record.updatedAtMillis)
        append(",\"contentHash\":")
            .append(record.contentHash?.let { TryOnSemiAuto.jsonQuote(it) } ?: "null")
        append('}')
    }

    private fun decodeRecord(line: String): TryOnRemoteRecord? {
        val id = TryOnSemiAuto.jsonStringField(line, "id") ?: return null
        val state = TryOnRemoteState.fromWireName(
            TryOnSemiAuto.jsonStringField(line, "state"),
        ) ?: return null
        fun boolField(name: String): Boolean =
            Regex("\"$name\"\\s*:\\s*true").containsMatchIn(line)
        val updated = Regex("\"updatedAtMillis\"\\s*:\\s*(-?\\d+)")
            .find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return TryOnRemoteRecord(
            id = id,
            state = state,
            ackPending = boolField("ackPending"),
            resultSha256 = TryOnSemiAuto.jsonStringField(line, "resultSha256"),
            cancelUnconfirmed = boolField("cancelUnconfirmed"),
            failureReason = TryOnSemiAuto.jsonStringField(line, "failureReason"),
            updatedAtMillis = updated,
            contentHash = TryOnSemiAuto.jsonStringField(line, "contentHash"),
        )
    }

    private fun readProps(file: File): Map<String, String> {
        if (!file.exists()) return emptyMap()
        return try {
            file.readLines(Charsets.UTF_8).mapNotNull { line ->
                val index = line.indexOf('=')
                if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
            }.toMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun writeAtomic(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "保存失败" }
        }
    }

    companion object {
        const val DIR: String = "tryon-semi-auto"
    }
}
