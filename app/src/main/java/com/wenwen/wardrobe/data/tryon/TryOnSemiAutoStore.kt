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
    /**
     * 这条请求属于哪套搭配（Issue #420 片 1）：同套已有活动请求时
     * 靠它在客户端幂等拦截，不再靠服务端哈希兜底。旧记录没有这个
     * 字段，解码为空，调用方回退手动队列记录的 outfitId 对号。
     */
    val outfitId: String? = null,
    /**
     * 本套第几次尝试（Issue #420 片 1）：失败重试、重新生成都是
     * 新请求 id 加新尝试号，旧失败或旧结果记录保留不覆盖。
     */
    val attempt: Int = 1,
    /**
     * 入队时间（Issue #420 片 1）：服务端受理成功那一刻，
     * 「已等待约 X 分钟」按它算。旧记录为 0，展示回退更新时间。
     */
    val enqueuedAtMillis: Long = 0L,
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
 * 队列地址与令牌不写死，未配置时功能关闭，手动队列不受影响；
 * 唯一例外是短码兑换的 rendezvous 地址常量（Issue #645，见
 * TryOnConfigCode.RENDEZVOUS_BASE_URL 取舍注释），它不进本存储。
 */
class TryOnSemiAutoStore(
    val filesDir: File,
    private val cipher: SecretCipher = AndroidKeyStoreCipher(),
) : PendingConfigCodeStore {
    private val dir: File get() = File(filesDir, DIR)
    private val configFile: File get() = File(dir, "config.properties")
    private val consentFile: File get() = File(dir, "consent.properties")
    private val deviceIdFile: File get() = File(dir, "device-id.properties")
    private val pendingRevokeFile: File get() = File(dir, "pending-consent-revokes.properties")
    private val recordsFile: File get() = File(dir, "remote-records.jsonl")
    private val unseenDoneFile: File get() = File(dir, "unseen-done.properties")
    private val notifiedDoneFile: File get() = File(dir, "notified-done.properties")
    private val bannerShownDoneFile: File
        get() = File(dir, "banner-shown-done.properties")
    private val cancelIntentFile: File get() = File(dir, "cancel-intent.properties")
    private val pendingConfigCodeFile: File
        get() = File(dir, "config-code-pending.properties")
    val personPhotoFile: File get() = File(dir, "person-photo.jpg")

    @Synchronized
    fun loadConfig(): TryOnSemiAuto.Config {
        val props = readProps(configFile)
        val token = props["tokenEnc"]?.let { cipher.decrypt(it) } ?: ""
        return TryOnSemiAuto.Config(
            baseUrl = props["baseUrl"] ?: "",
            token = token,
            expiresAtMillis = props["expiresAtMillis"]?.toLongOrNull(),
            keyId = props["keyId"]?.takeIf { it.isNotBlank() },
            issuer = props["issuer"]?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * 一次写全再原子 rename：导入三步全绿后调用即原子替换旧配置，
     * 中途失败旧文件原样。元数据为空就不写，手动保存不继承旧导入
     * 配置的有效期与钥标识（Issue #402）。令牌只存密文，不存明文副本。
     */
    @Synchronized
    fun saveConfig(config: TryOnSemiAuto.Config) {
        dir.mkdirs()
        val text = buildString {
            append("baseUrl=").append(TryOnSemiAuto.normalizedBaseUrl(config.baseUrl)).append('\n')
            if (config.token.isNotBlank()) {
                append("tokenEnc=").append(cipher.encrypt(config.token.trim())).append('\n')
            }
            config.expiresAtMillis?.let {
                append("expiresAtMillis=").append(it).append('\n')
            }
            config.keyId?.takeIf { it.isNotBlank() }?.let {
                append("keyId=").append(it).append('\n')
            }
            config.issuer?.takeIf { it.isNotBlank() }?.let {
                append("issuer=").append(it).append('\n')
            }
        }
        writeAtomic(configFile, text)
    }

    @Synchronized
    fun clearConfig() {
        configFile.delete()
    }

    /**
     * 待完成兑换的幂等暂存（Issue #645 片 2）：kind 明文，码哈希
     * 与幂等键都与令牌同口径加密存私有目录，不存明文码；码哈希
     * 加密存防 8 位码空间被离线枚举。跨进程死亡保留到兑换终局。
     * 形状不对、缺码哈希（旧格式）或解不开按无暂存处理，调用方
     * 生成新键。
     */
    @Synchronized
    override fun loadPendingConfigCodeRedeem(): PendingConfigCodeRedeem? {
        val props = readProps(pendingConfigCodeFile)
        val kind = props["kind"]?.takeIf { it.isNotBlank() } ?: return null
        val codeHash = props["codeHashEnc"]?.let { cipher.decrypt(it) }
            ?: return null
        if (!TryOnConfigCode.isValidCodeHash(codeHash)) return null
        val key = props["keyEnc"]?.let { cipher.decrypt(it) } ?: return null
        if (!TryOnConfigCode.isValidIdempotencyKey(key)) return null
        return PendingConfigCodeRedeem(kind, codeHash, key)
    }

    @Synchronized
    override fun savePendingConfigCodeRedeem(pending: PendingConfigCodeRedeem) {
        dir.mkdirs()
        writeAtomic(
            pendingConfigCodeFile,
            "kind=${pending.kind}\n" +
                "codeHashEnc=${cipher.encrypt(pending.codeHash)}\n" +
                "keyEnc=${cipher.encrypt(pending.idempotencyKey)}\n",
        )
    }

    @Synchronized
    override fun clearPendingConfigCodeRedeem() {
        pendingConfigCodeFile.delete()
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
        // Keep an already-generated credential when only the id was lost.
        val credentialEnc = readProps(deviceIdFile)["credentialEnc"]
        dir.mkdirs()
        writeAtomic(
            deviceIdFile,
            "deviceId=$generated\n" +
                (credentialEnc?.let { "credentialEnc=$it\n" } ?: ""),
        )
        return generated
    }

    /**
     * 本机独立设备凭据：32 字节随机密钥，KeyStore 加密存私有目录，
     * 首次登记时服务端只存它的哈希并绑定 deviceId。之后同意登记、
     * 撤回、标记与任务访问都带它，共享令牌加自报 deviceId 冒充不了
     * 本机。清空数据不轮换（待删标记与待撤回同意还要靠它确认），
     * 卸载随私有目录消失，换机不继承。
     */
    @Synchronized
    fun deviceCredential(): String {
        val props = readProps(deviceIdFile)
        val existing = props["credentialEnc"]?.let { cipher.decrypt(it) }
        if (existing != null && existing.matches(Regex("[A-Za-z0-9_-]{32,128}"))) {
            return existing
        }
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val generated = bytes.joinToString("") { "%02x".format(it) }
        val deviceId = props["deviceId"]?.takeIf {
            it.matches(Regex("[A-Za-z0-9_-]{16,64}"))
        } ?: deviceId()
        dir.mkdirs()
        writeAtomic(
            deviceIdFile,
            "deviceId=$deviceId\ncredentialEnc=${cipher.encrypt(generated)}\n",
        )
        return generated
    }

    /**
     * 待确认的服务端同意撤回：scope（null 记为 all）到撤回时间。
     * 撤回先落盘再发网络，失败/未配置都保留，下次刷新或恢复配置
     * 后重试；服务端确认才清。本地标记删完不代替服务端撤回确认。
     */
    @Synchronized
    fun pendingConsentRevokes(): Map<String?, Long> =
        readProps(pendingRevokeFile).entries.mapNotNull { (key, value) ->
            val at = value.toLongOrNull() ?: return@mapNotNull null
            (if (key == "all") null else key) to at
        }.toMap()

    @Synchronized
    fun markPendingConsentRevoke(scope: String?, nowMillis: Long) {
        val next = pendingConsentRevokes().toMutableMap()
        val key = scope
        val existing = next[key]
        if (existing == null || nowMillis > existing) next[key] = nowMillis
        savePendingConsentRevokes(next)
    }

    /** 只清掉与本次确认同一时间戳的那条，更晚的新撤回不被旧成功清掉。 */
    @Synchronized
    fun clearPendingConsentRevoke(scope: String?, revokedAtMillis: Long) {
        val current = pendingConsentRevokes()
        if (current[scope] != revokedAtMillis) return
        savePendingConsentRevokes(current - scope)
    }

    private fun savePendingConsentRevokes(pending: Map<String?, Long>) {
        dir.mkdirs()
        writeAtomic(
            pendingRevokeFile,
            pending.entries.joinToString("") { (scope, at) ->
                "${scope ?: "all"}=$at\n"
            },
        )
    }

    fun hasPersonPhoto(): Boolean {
        recoverPersonPhotoBackup()
        return personPhotoFile.isFile && personPhotoFile.length() > 0L
    }

    /**
     * 换照失败恢复兜底（Issue #437 终审 P1）：旧照只剩 .bak 时
     * 把它挪回正式路径，挪不动就复制回去，旧照不丢在备份名下。
     */
    @Synchronized
    private fun recoverPersonPhotoBackup() {
        val backup = File(dir, "person-photo.jpg.bak")
        if (personPhotoFile.exists() || !backup.isFile) return
        if (!backup.renameTo(personPhotoFile)) {
            runCatching {
                backup.copyTo(personPhotoFile, overwrite = true)
                backup.delete()
            }
        }
    }

    /** 人物照来源：用户现选后压缩副本存私有目录，可更换可删除，不存相册原图。 */
    @Synchronized
    fun savePersonPhoto(jpegBytes: ByteArray) {
        dir.mkdirs()
        recoverPersonPhotoBackup()
        val tmp = File(dir, "person-photo.jpg.tmp")
        val backup = File(dir, "person-photo.jpg.bak")
        tmp.writeBytes(jpegBytes)
        // 先把旧照挪到备份再换新照（Issue #437 终审 P1）：换入失败
        // 恢复旧照，绝不先删旧照再赌改名成功。
        backup.delete()
        val hadOld = personPhotoFile.exists() &&
            personPhotoFile.renameTo(backup)
        if (!tmp.renameTo(personPhotoFile)) {
            tmp.delete()
            if (hadOld && !backup.renameTo(personPhotoFile)) {
                // 恢复改名也失败时复制回正式路径；再失败 .bak 留着，
                // hasPersonPhoto 下次自愈恢复，旧照不丢。
                runCatching {
                    backup.copyTo(personPhotoFile, overwrite = true)
                    backup.delete()
                }
            }
            check(false) { "人物照保存失败" }
        }
        backup.delete()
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

    /**
     * 未查看的已完成结果（Issue #438 红点）：存请求 id 与首次
     * 发现完成的时间戳（Issue #628，值即发现时刻 epoch 毫秒，
     * 不是记录 updatedAt，后者会被 ack 等后续写刷新）。旧版
     * 只写 id=1，读到 1 视为发现时间未知（记 0），横幅判定
     * 对未知时间不弹、只留红点，旧单残留不再每次冷启误弹；
     * 旧版读新文件只认键名，同样不崩。查看上身图后清除。
     */
    fun loadUnseenDoneIds(): Set<String> = loadIdSet(unseenDoneFile)

    /** 未查看结果的首次发现时刻；0 表示旧格式未知时间。 */
    fun loadUnseenDoneAtMillis(): Map<String, Long> =
        readProps(unseenDoneFile).entries
            .filter { it.key.isNotBlank() }
            .associate { (id, value) ->
                id to if (value == "1") {
                    0L
                } else {
                    value.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                }
            }

    /**
     * 记一笔未查看。已在集合里保留首次发现时刻不刷新，
     * 重复刷新不把旧单洗成新单（Issue #628）。
     */
    @Synchronized
    fun markDoneUnseen(
        requestId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        if (requestId.isBlank()) return
        val current = loadUnseenDoneAtMillis()
        if (requestId in current) return
        saveUnseenDone(current + (requestId to nowMillis.coerceAtLeast(0L)))
    }

    @Synchronized
    fun markDoneSeen(requestId: String) {
        val current = loadUnseenDoneAtMillis()
        if (requestId !in current) return
        saveUnseenDone(current - requestId)
    }

    private fun saveUnseenDone(unseenAtMillis: Map<String, Long>) {
        dir.mkdirs()
        writeAtomic(
            unseenDoneFile,
            if (unseenAtMillis.isEmpty()) {
                ""
            } else {
                unseenAtMillis.entries.sortedBy { it.key }
                    .joinToString("\n") { (id, atMillis) ->
                        // 未知时间写回旧值 1，降级旧版与再升级
                        // 都仍按未知处理，不冒充刚发现。
                        "$id=${if (atMillis > 1L) atMillis else 1}"
                    } + "\n"
            },
        )
    }

    /**
     * 已展示过就绪横幅的请求 id（Issue #628 落盘去重）：
     * 与未读红点分开记账，横幅同一记录只弹一次，进程重启
     * 不复弹，红点保留到真正查看。只存请求 id，旧版忽略
     * 此文件不崩。
     */
    fun loadBannerShownDoneIds(): Set<String> = loadIdSet(bannerShownDoneFile)

    /** 记一笔横幅已展示；返回 true 表示首次，false 表示此前已展示。 */
    @Synchronized
    fun markBannerShownDone(requestId: String): Boolean {
        if (requestId.isBlank()) return false
        val current = loadBannerShownDoneIds()
        if (requestId in current) return false
        saveIdSet(bannerShownDoneFile, current + requestId)
        return true
    }

    /**
     * 已弹过完成通知的请求 id（Issue #446 去重）：与未读红点分开
     * 记账，查看清红点不让通知复弹，重复结果回写只弹一次。
     * 只存请求 id，旧版忽略此文件不崩。
     */
    fun loadNotifiedDoneIds(): Set<String> = loadIdSet(notifiedDoneFile)

    /** 记一笔已弹；返回 true 表示首次记账，false 表示此前已弹过。 */
    @Synchronized
    fun markDoneNotified(requestId: String): Boolean {
        if (requestId.isBlank()) return false
        val current = loadNotifiedDoneIds()
        if (requestId in current) return false
        saveIdSet(notifiedDoneFile, current + requestId)
        return true
    }

    private fun loadIdSet(file: File): Set<String> =
        readProps(file).keys.filter { it.isNotBlank() }.toSet()

    private fun saveIdSet(file: File, ids: Set<String>) {
        dir.mkdirs()
        writeAtomic(
            file,
            if (ids.isEmpty()) {
                ""
            } else {
                ids.sorted().joinToString("\n") { "$it=1" } + "\n"
            },
        )
    }

    /**
     * 发送中取消意图（Issue #438）：按搭配 id 落盘带时刻，离开页面
     * 或杀进程后刷新仍执行墓碑取消；过期意图自动失效，不误杀
     * 之后的新发送。旧版忽略此文件不崩。
     */
    fun loadCancelIntents(nowMillis: Long): Map<String, Long> =
        readProps(cancelIntentFile).entries.mapNotNull { (id, value) ->
            val at = value.substringBefore(':').toLongOrNull()
                ?: return@mapNotNull null
            if (id.isBlank() || nowMillis - at > CANCEL_INTENT_TTL_MILLIS) {
                null
            } else {
                id to at
            }
        }.toMap()

    @Synchronized
    fun markCancelIntent(outfitId: String, nowMillis: Long, sendSeq: Long = 0L) {
        if (outfitId.isBlank()) return
        val current = readProps(cancelIntentFile)
            .filterKeys { it in loadCancelIntents(nowMillis) }
        val next = current + (outfitId to "$nowMillis:$sendSeq")
        dir.mkdirs()
        writeAtomic(
            cancelIntentFile,
            next.entries.sortedBy { it.key }
                .joinToString("\n") { "${it.key}=${it.value}" } + "\n",
        )
    }

    @Synchronized
    fun clearCancelIntent(outfitId: String, nowMillis: Long) {
        val current = readProps(cancelIntentFile)
            .filterKeys { it in loadCancelIntents(nowMillis) }
        if (outfitId !in current) return
        val next = current - outfitId
        dir.mkdirs()
        writeAtomic(
            cancelIntentFile,
            if (next.isEmpty()) {
                ""
            } else {
                next.entries.sortedBy { it.key }
                    .joinToString("\n") { "${it.key}=${it.value}" } + "\n"
            },
        )
    }

    /**
     * 只清序号更早的旧意图（Issue #438）：同毫秒点击与取消也
     * 靠发送序号区分，本次发送中取消的意图保留。
     */
    @Synchronized
    fun clearCancelIntentIfBeforeSeq(
        outfitId: String,
        beforeSeq: Long,
        nowMillis: Long,
    ) {
        if (outfitId !in loadCancelIntents(nowMillis)) return
        val seq = readProps(cancelIntentFile)[outfitId]
            ?.substringAfter(':', "0")?.toLongOrNull() ?: 0L
        if (seq < beforeSeq) clearCancelIntent(outfitId, nowMillis)
    }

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
        append(",\"outfitId\":")
            .append(record.outfitId?.let { TryOnSemiAuto.jsonQuote(it) } ?: "null")
        append(",\"attempt\":").append(record.attempt)
        append(",\"enqueuedAtMillis\":").append(record.enqueuedAtMillis)
        append('}')
    }

    private fun decodeRecord(line: String): TryOnRemoteRecord? {
        val id = TryOnSemiAuto.jsonStringField(line, "id") ?: return null
        val state = TryOnRemoteState.fromWireName(
            TryOnSemiAuto.jsonStringField(line, "state"),
        ) ?: return null
        fun boolField(name: String): Boolean =
            Regex("\"$name\"\\s*:\\s*true").containsMatchIn(line)
        fun longField(name: String): Long =
            Regex("\"$name\"\\s*:\\s*(-?\\d+)")
                .find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        return TryOnRemoteRecord(
            id = id,
            state = state,
            ackPending = boolField("ackPending"),
            resultSha256 = TryOnSemiAuto.jsonStringField(line, "resultSha256"),
            cancelUnconfirmed = boolField("cancelUnconfirmed"),
            failureReason = TryOnSemiAuto.jsonStringField(line, "failureReason"),
            updatedAtMillis = longField("updatedAtMillis"),
            contentHash = TryOnSemiAuto.jsonStringField(line, "contentHash"),
            // 旧记录没有这三项：搭配回退手动队列对号，尝试号按第一次，
            // 入队时间展示回退更新时间，不把旧单误判成新单。
            outfitId = TryOnSemiAuto.jsonStringField(line, "outfitId"),
            attempt = longField("attempt").toInt().coerceAtLeast(1),
            enqueuedAtMillis = longField("enqueuedAtMillis"),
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

    /**
     * 同目录临时文件写全、刷盘后原子移动替换（Issue #402）：替换失败
     * 旧文件原样保留，绝不先删旧文件再改名。导入三步全绿后的单次
     * saveConfig 靠这里保证不出现半替换状态。
     */
    private fun writeAtomic(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        java.io.FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        try {
            java.nio.file.Files.move(
                tmp.toPath(), file.toPath(),
                java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            // 同目录移动在 Android 上即 rename；不支持原子标记时退回
            // 普通移动，仍是单次 rename，不先删旧文件。
            java.nio.file.Files.move(
                tmp.toPath(), file.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    companion object {
        const val CANCEL_INTENT_TTL_MILLIS = 10 * 60 * 1000L
        const val DIR: String = "tryon-semi-auto"
    }
}
