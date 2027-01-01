package com.ren3.ss

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * APP 控制状态（来自网站 api/app_state.php）
 *
 * 三块内容：
 *   - maintenance：维护开关 + 维护公告（开启后 APP 进不去，只能退出）
 *   - announce   ：启动公告（只在启动时弹，内容与本地缓存一致就不弹）
 *   - update     ：APK 更新信息（版本号 / 下载链接 / 是否强制 / 更新内容）
 */
data class AppState(
    val ready: Boolean = false,
    val maintenance: Boolean = false,
    val maintenanceNotice: String = "",
    val announce: String = "",
    val versionName: String = "",
    /** 云端版本号（YYMMDD）；跟本机版本号比大小决定要不要提示更新 */
    val versionCode: Int = 0,
    val apkUrl: String = "",
    val forceUpdate: Boolean = false,
    val changelog: String = ""
) {

    /** 存成本地缓存（拉不到服务器时用它兜底） */
    fun toJson(): String {
        val o = JSONObject()
        o.put("ready", ready)
        o.put("maintenance", maintenance)
        o.put("maintenanceNotice", maintenanceNotice)
        o.put("announce", announce)
        o.put("versionName", versionName)
        o.put("versionCode", versionCode)
        o.put("apkUrl", apkUrl)
        o.put("forceUpdate", forceUpdate)
        o.put("changelog", changelog)
        return o.toString()
    }

    companion object {
        fun fromJson(text: String): AppState? {
            if (text.isBlank()) return null
            return try {
                val o = JSONObject(text)
                AppState(
                    ready = o.optBoolean("ready", false),
                    maintenance = o.optBoolean("maintenance", false),
                    maintenanceNotice = o.optString("maintenanceNotice", ""),
                    announce = o.optString("announce", ""),
                    versionName = o.optString("versionName", ""),
                    versionCode = o.optInt("versionCode", 0),
                    apkUrl = o.optString("apkUrl", ""),
                    forceUpdate = o.optBoolean("forceUpdate", false),
                    changelog = o.optString("changelog", "")
                )
            } catch (e: Throwable) {
                null
            }
        }
    }
}

/**
 * 比较版本名（按数字分段比）
 *
 * "2.10" > "2.9" > "2.0"，纯字符串比较会得出 "2.10" < "2.9"，所以要分段转数字。
 * 无法识别的段按 0 处理。
 */
fun compareVersionName(a: String, b: String): Int {
    val pa = a.trim().split('.', '-', '_').map { it.toIntOrNull() ?: 0 }
    val pb = b.trim().split('.', '-', '_').map { it.toIntOrNull() ?: 0 }
    val n = maxOf(pa.size, pb.size)
    for (i in 0 until n) {
        val x = pa.getOrElse(i) { 0 }
        val y = pb.getOrElse(i) { 0 }
        if (x != y) {
            return if (x > y) 1 else -1
        }
    }
    return 0
}

/**
 * 拉取 APP 控制状态
 *
 * 这个接口在网站端**不计入 API 调用统计**。
 */
suspend fun fetchAppState(ctx: Context): Result<AppState> = withContext(Dispatchers.IO) {
    runCatching {
        val obj = JSONObject(
            ApiClient.httpGetPublic(ApiClient.base(ctx) + "/api/app_state.php")
        )
        if (!obj.optBoolean("success", false)) {
            throw RuntimeException(obj.optString("error", "状态获取失败"))
        }
        val m = obj.optJSONObject("maintenance")
        val a = obj.optJSONObject("announce")
        val u = obj.optJSONObject("update")
        AppState(
            ready = obj.optBoolean("ready", false),
            maintenance = m?.optBoolean("enabled", false) ?: false,
            maintenanceNotice = m?.optString("notice", "") ?: "",
            announce = a?.optString("text", "") ?: "",
            versionName = u?.optString("version_name", "") ?: "",
            versionCode = u?.optInt("version_code", 0) ?: 0,
            apkUrl = u?.optString("apk_url", "") ?: "",
            forceUpdate = u?.optBoolean("force", false) ?: false,
            changelog = u?.optString("changelog", "") ?: ""
        )
    }
}
