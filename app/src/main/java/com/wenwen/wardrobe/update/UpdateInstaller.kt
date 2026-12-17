package com.wenwen.wardrobe.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

/** 安装前复核 APK 身份，再打开系统安装确认页。 */
object UpdateInstaller {
    fun currentVersion(context: Context): Pair<String, Long> {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return (info.versionName ?: "未知版本") to info.longVersionCode
    }

    fun verifyArchive(context: Context, apk: File, manifest: UpdateManifest) {
        val flags = PackageManager.PackageInfoFlags.of(
            PackageManager.GET_SIGNING_CERTIFICATES.toLong(),
        )
        val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: error("安装包无法读取")
        require(archive.packageName == UpdateChannelConfig.PACKAGE_NAME) { "安装包包名不一致" }
        require(archive.longVersionCode == manifest.versionCode) { "安装包版本不一致" }
        require(archive.longVersionCode > currentVersion(context).second) {
            "安装包不是更新版本"
        }
        val current = context.packageManager.getPackageInfo(context.packageName, flags)
        require(signingDigests(current) == signingDigests(archive)) {
            "安装包签名不一致"
        }
    }

    fun launchInstall(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun signingDigests(info: PackageInfo): Set<String> {
        val signingInfo = info.signingInfo ?: return emptySet()
        val signatures = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }
        return signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}
