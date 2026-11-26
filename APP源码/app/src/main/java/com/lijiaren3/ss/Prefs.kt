package com.lijiaren3.ss

import android.content.Context
import java.io.File

/**
 * 本地偏好与文件存储
 *
 * - SharedPreferences：主题 / 语言 / 配置来源 / 配置 JSON 备份
 * - 应用外部目录：ss_config.json（用户可见，方便自己改）
 */
object Prefs {

    private const val PREF = "ss_ui"
    private const val KEY_THEME_DARK = "theme_dark"
    private const val KEY_LANG = "lang"
    private const val KEY_CFG_SOURCE = "config_source"
    private const val KEY_SORT_PREF = "sort_pref"
    private const val KEY_CFG_JSON = "config_json"
    private const val KEY_ANNOUNCE_CACHE = "announce_cache"
    private const val KEY_APP_STATE_CACHE = "app_state_cache"

    const val CFG_CLOUD = "cloud"
    const val CFG_LOCAL = "local"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    // ---------- 主题 ----------

    // 首次安装默认深色主题
    fun isDark(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_THEME_DARK, true)

    fun setDark(ctx: Context, dark: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_THEME_DARK, dark).apply()
    }

    // ---------- 语言 ----------

    fun lang(ctx: Context): String = prefs(ctx).getString(KEY_LANG, "zh") ?: "zh"

    fun setLang(ctx: Context, lang: String) {
        prefs(ctx).edit().putString(KEY_LANG, lang).apply()
    }

    // ---------- 配置来源 ----------

    fun configSource(ctx: Context): String =
        prefs(ctx).getString(KEY_CFG_SOURCE, CFG_CLOUD) ?: CFG_CLOUD

    fun setConfigSource(ctx: Context, source: String) {
        prefs(ctx).edit().putString(KEY_CFG_SOURCE, source).apply()
    }

    fun configJson(ctx: Context): String = prefs(ctx).getString(KEY_CFG_JSON, "") ?: ""

    fun setConfigJson(ctx: Context, json: String) {
        prefs(ctx).edit().putString(KEY_CFG_JSON, json).apply()
    }

    // ---------- 排序偏好 ----------

    /** 默认顺序：按 ID 从小到大 */
    const val SORT_DEFAULT = "default"

    /** 权重优先：weight 大的排前面 */
    const val SORT_WEIGHT = "weight"

    /** 到期优先：快到期的排前面，无限期排最后 */
    const val SORT_EXPIRE = "expire"

    fun sortPref(ctx: Context): String =
        prefs(ctx).getString(KEY_SORT_PREF, SORT_DEFAULT) ?: SORT_DEFAULT

    fun setSortPref(ctx: Context, value: String) {
        prefs(ctx).edit().putString(KEY_SORT_PREF, value).apply()
    }

    // ---------- 公告 / APP 控制缓存 ----------

    /** 上次弹过的公告内容；云端内容与它一致时不再弹窗 */
    fun announceCache(ctx: Context): String =
        prefs(ctx).getString(KEY_ANNOUNCE_CACHE, "") ?: ""

    fun setAnnounceCache(ctx: Context, text: String) {
        prefs(ctx).edit().putString(KEY_ANNOUNCE_CACHE, text).apply()
    }

    /** 上次拉到的 APP 控制状态（JSON）；拉不到服务器时用它兜底 */
    fun appStateCache(ctx: Context): String =
        prefs(ctx).getString(KEY_APP_STATE_CACHE, "") ?: ""

    fun setAppStateCache(ctx: Context, json: String) {
        prefs(ctx).edit().putString(KEY_APP_STATE_CACHE, json).apply()
    }

    // ---------- 配置文件 ----------

    fun configFile(ctx: Context): File =
        File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "ss_config.json")

    fun readConfigFile(ctx: Context): String {
        val f = configFile(ctx)
        return if (f.exists()) (f.readText() ?: "") else ""
    }

    fun writeConfigFile(ctx: Context, content: String) {
        val f = configFile(ctx)
        f.parentFile?.mkdirs()
        f.writeText(content)
    }

}
