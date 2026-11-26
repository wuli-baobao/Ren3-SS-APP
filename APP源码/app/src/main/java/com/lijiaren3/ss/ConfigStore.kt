package com.lijiaren3.ss

import org.json.JSONArray
import org.json.JSONObject

/**
 * 配置项缓存（Boss 种类 / 预计星数 / 属性1 / 属性2）
 *
 * 数据来自网站 /api/ss_config.json，由 admin.php 维护。
 */
object ConfigStore {

    @Volatile
    var bossTypes: Array<String> = emptyArray()

    @Volatile
    var stars: Array<String> = emptyArray()

    @Volatile
    var attr1: Array<String> = emptyArray()

    @Volatile
    var attr2: Array<String> = emptyArray()

    fun apply(json: JSONObject) {
        bossTypes = json.optJSONArray("boss_types").toStringArray()
        stars = json.optJSONArray("stars").toStringArray()
        attr1 = json.optJSONArray("attr1").toStringArray()
        attr2 = json.optJSONArray("attr2").toStringArray()
    }

    /** 配置摘要：Boss 种类 / 星数 / 属性 的数量 */
    data class ConfigSummary(
        val bossCount: Int,
        val starCount: Int,
        /** 属性1 与属性2 合并后的总数 */
        val attrCount: Int
    ) {
        val text: String
            get() = "$bossCount 个 Boss / $starCount 个星数 / $attrCount 个属性"
    }

    /** 统计各类配置项数量，用于给用户看 */
    fun summary(json: JSONObject): ConfigSummary = ConfigSummary(
        bossCount = json.optJSONArray("boss_types")?.length() ?: 0,
        starCount = json.optJSONArray("stars")?.length() ?: 0,
        attrCount = (json.optJSONArray("attr1")?.length() ?: 0) +
                (json.optJSONArray("attr2")?.length() ?: 0)
    )

    /** 属性1 + 属性2 合并成 note，固定 "A + B" 格式，保证可逆 */
    fun combineAttrToNote(a1: String, a2: String): String = "$a1 + $a2"

    /** note 拆回 属性1 / 属性2 */
    fun splitNoteToAttr(note: String): Pair<String, String> {
        if (note.isBlank()) return "无" to "无"
        val idx = note.indexOf(" + ")
        if (idx < 0) return note.trim() to "无"
        return note.substring(0, idx).trim() to note.substring(idx + 3).trim()
    }

    /**
     * 展示用：属性1 + 属性2
     *
     * 规则（照老版 DataStore.formatNoteForDisplay）：
     * - 两个都是"无"（或空）→ 整段不显示
     * - 只有一个是"无" → 只显示另一个
     * - 两个都有 → 显示 "属性1 + 属性2"
     */
    fun formatNoteForDisplay(note: String): String {
        if (note.isBlank()) return ""
        val n = note.trim()
        val idx = n.indexOf(" + ")
        if (idx < 0) return n
        val a1 = n.substring(0, idx).trim()
        val a2 = n.substring(idx + 3).trim()
        val a1Empty = a1.isEmpty() || a1 == "无"
        val a2Empty = a2.isEmpty() || a2 == "无"
        return when {
            a1Empty && a2Empty -> ""
            a1Empty -> a2
            a2Empty -> a1
            else -> "$a1 + $a2"
        }
    }

    private fun JSONArray?.toStringArray(): Array<String> {
        if (this == null) return emptyArray()
        val out = ArrayList<String>(length())
        for (i in 0 until length()) {
            out.add(optString(i, ""))
        }
        return out.toTypedArray()
    }
}
