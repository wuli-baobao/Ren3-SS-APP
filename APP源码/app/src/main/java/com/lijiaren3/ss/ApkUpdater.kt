package com.lijiaren3.ss

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * APK 更新：下载 + 调系统安装
 *
 * 下载走 HttpURLConnection（不引入第三方库），装完直接调系统安装程序。
 */
object ApkUpdater {

    /** 下载 APK 到 cacheDir/update/，onProgress(0~100) */
    suspend fun download(
        ctx: Context,
        url: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (url.isBlank()) throw RuntimeException("下载地址为空")

            val dir = File(ctx.cacheDir, "update")
            if (!dir.exists()) dir.mkdirs()
            // 先删掉旧的，避免装到一半的旧包
            val out = File(dir, "ssplus_update.apk")
            if (out.exists()) out.delete()

            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "SSPlus-Updater")
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw RuntimeException("下载失败 HTTP $code")

                val total = conn.contentLength
                val input = conn.inputStream
                FileOutputStream(out).use { fos ->
                    val buf = ByteArray(8192)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        fos.write(buf, 0, n)
                        read += n
                        if (total > 0) {
                            // 进度回调会改 Compose 状态，必须回主线程
                            withContext(Dispatchers.Main) {
                                onProgress(((read * 100) / total).toInt().coerceIn(0, 99))
                            }
                        }
                    }
                    fos.flush()
                }
                withContext(Dispatchers.Main) { onProgress(100) }
                out
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * 拉起系统安装界面
     * @return false 表示还没拿到「安装未知应用」授权
     */
    fun install(ctx: Context, file: File): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !ctx.packageManager.canRequestPackageInstalls()
        ) {
            return false
        }
        return try {
            val uri = FileProvider.getUriForFile(
                ctx, ctx.packageName + ".fileprovider", file
            )
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(uri, "application/vnd.android.package-archive")
            intent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            ctx.startActivity(intent)
            true
        } catch (e: Throwable) {
            false
        }
    }

    /** 跳到「允许安装未知应用」授权页 */
    fun openInstallPermission(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            intent.data = Uri.parse("package:" + ctx.packageName)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (e: Throwable) {
            try {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e2: Throwable) {
                // 实在跳不了就忽略
            }
        }
    }

    /** 用浏览器打开 APK 链接 */
    fun openInBrowser(ctx: Context, url: String) {
        if (url.isBlank()) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (e: Throwable) {
            // 忽略
        }
    }
}
