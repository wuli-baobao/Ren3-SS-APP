package com.lijiaren3.ss

import androidx.compose.ui.graphics.Color

/**
 * 极简白色板
 *
 * 全部颜色手写十六进制，不走 MaterialTheme.colorScheme，
 * 避免 Material3 默认色板带 primary 紫。
 * 色值与老版网站/APP 保持一致（浅色系 + 夜间 slate 系）。
 */
object Palette {
    // 浅色
    val lightBg = Color(0xFFF5F5F5)
    val lightCard = Color(0xFFFFFFFF)
    val lightText = Color(0xFF1F1F1F)
    val lightSub = Color(0xFF666666)
    val lightBorder = Color(0xFFF0F0F0)
    val lightChip = Color(0xFFF5F5F5)
    val lightField = Color(0xFFFCFCFC)
    val lightPrimary = Color(0xFFD32F2F)   // Boss 名红
    val lightInfoBg = Color(0xFFF5F5F5)   // 信息格底色

    // 深色
    val darkBg = Color(0xFF0F172A)
    val darkCard = Color(0xFF1E293B)
    val darkText = Color(0xFFF1F5F9)
    val darkSub = Color(0xFF94A3B8)
    val darkBorder = Color(0xFF334155)
    val darkChip = Color(0xFF263449)
    val darkField = Color(0xFF1E293B)
    val darkPrimary = Color(0xFFEF4444)
    val darkInfoBg = Color(0xFF0F172A)

    // 语义色（浅 / 深两套）
    val okLight = Color(0xFF10B981)
    val okDark = Color(0xFF34D399)
    val urgentLight = Color(0xFFF59E0B)
    val urgentDark = Color(0xFFFBBF24)
    val expiredLight = Color(0xFFEF4444)
    val expiredDark = Color(0xFFF87171)
    val infiniteLight = Color(0xFF3B82F6)
    val infiniteDark = Color(0xFF60A5FA)

    // 危险操作（删除）
    val danger = Color(0xFFEF4444)
}

/** 一套主题下的所有用色 */
data class AppColors(
    val bg: Color,
    val card: Color,
    val text: Color,
    val sub: Color,
    val border: Color,
    val chip: Color,
    val field: Color,
    val accent: Color,
    val accentText: Color,
    /** Boss 名（红） */
    val primary: Color,
    /** 危险操作（删除按钮） */
    val danger: Color,
    /** 信息格（预计/车头/队员）底色 */
    val infoBg: Color,
    /** 倒计时条：正常 / 紧急 / 已过期 / 无限 */
    val ok: Color,
    val urgent: Color,
    val expired: Color,
    val infinite: Color,
    /** 倒计时条底色透明度（浅色 10%，深色 20%） */
    val expireBgAlpha: Float
) {
    companion object {
        fun of(dark: Boolean) = if (dark) {
            AppColors(
                bg = Palette.darkBg,
                card = Palette.darkCard,
                text = Palette.darkText,
                sub = Palette.darkSub,
                border = Palette.darkBorder,
                chip = Palette.darkChip,
                field = Palette.darkField,
                accent = Palette.darkText,
                accentText = Palette.darkBg,
                primary = Palette.darkPrimary,
                danger = Palette.danger,
                infoBg = Palette.darkInfoBg,
                ok = Palette.okDark,
                urgent = Palette.urgentDark,
                expired = Palette.expiredDark,
                infinite = Palette.infiniteDark,
                expireBgAlpha = 0.20f
            )
        } else {
            AppColors(
                bg = Palette.lightBg,
                card = Palette.lightCard,
                text = Palette.lightText,
                sub = Palette.lightSub,
                border = Palette.lightBorder,
                chip = Palette.lightChip,
                field = Palette.lightField,
                accent = Palette.lightText,
                accentText = Color(0xFFFFFFFF),
                primary = Palette.lightPrimary,
                danger = Palette.danger,
                infoBg = Palette.lightInfoBg,
                ok = Palette.okLight,
                urgent = Palette.urgentLight,
                expired = Palette.expiredLight,
                infinite = Palette.infiniteLight,
                expireBgAlpha = 0.10f
            )
        }
    }
}

/** 字号刻度：正文 13–15sp，标题 18sp */
object Dimens {
    const val TITLE = 18
    const val BODY = 14
    const val LABEL = 13
    const val SMALL = 12
}
