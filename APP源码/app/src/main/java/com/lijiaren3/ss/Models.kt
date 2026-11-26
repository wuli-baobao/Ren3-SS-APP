package com.lijiaren3.ss

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * SS+ 一条数据
 *
 * 字段与家族站 ss_plus 表 / ss_list.php 返回保持一一对应。
 */
data class SSItem(
    val id: Long = 0L,
    val bossType: String = "",
    val expectedStars: String = "",
    val leader: String = "",
    val member1: String = "",
    val member2: String = "",
    val member3: String = "",
    val member4: String = "",
    val weight: Int = 0,
    /** 到期时间，格式 yyyy-MM-dd HH:mm:ss；空串 = 无限期 */
    val expirationTime: String = "",
    val isVisible: Int = 1,
    /** 备注 = 属性1 + 属性2 合并而成 */
    val note: String = ""
) {
    /** 到期时间戳；空或解析失败视为无限期 */
    fun expireAt(): Long? = DateUtil.parseDateTime(expirationTime)

    fun isExpired(now: Long = System.currentTimeMillis()): Boolean {
        val e = expireAt() ?: return false
        return e < now
    }
}

object DateUtil {
    const val PATTERN = "yyyy-MM-dd HH:mm:ss"

    fun parseDateTime(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        return try {
            SimpleDateFormat(PATTERN, Locale.US).parse(s.trim())?.time
        } catch (e: Exception) {
            null
        }
    }

    fun formatDateTime(millis: Long): String =
        SimpleDateFormat(PATTERN, Locale.US).format(Date(millis))

    /** 现在 + N 天 N 时 N 分 N 秒 */
    fun nowPlus(days: Int, hours: Int, minutes: Int, seconds: Int): Long =
        System.currentTimeMillis() +
            days * 86_400_000L + hours * 3_600_000L + minutes * 60_000L + seconds * 1_000L
}
