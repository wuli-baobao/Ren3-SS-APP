package com.lijiaren3.ss

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 到期时间的展示文本 + 色调 + 底色 */
data class ExpireInfo(val text: String, val tone: Color, val bg: Color)

/**
 * 到期时间换算（规则照老版 SSAdapter.setExpire）
 *
 * - 无限 → 蓝
 * - 已过期 → 红（整行半透明由调用方处理）
 * - 主页：天>0 显示「剩余 X天 Y时Z分W秒」，天=0 显示「剩余 Y时Z分W秒」
 * - 主页：不足 1 小时用橙色告警
 * - 后台：显示绝对时间，统一橙色
 */
fun expireInfo(
    item: SSItem,
    now: Long = System.currentTimeMillis(),
    colors: AppColors,
    homeMode: Boolean = true
): ExpireInfo {
    val exp = item.expireAt()

    // 无限
    if (exp == null) {
        return ExpireInfo("无限", colors.infinite, colors.infinite.copy(alpha = colors.expireBgAlpha))
    }

    // 已过期
    if (exp < now) {
        return ExpireInfo("已过期", colors.expired, colors.expired.copy(alpha = colors.expireBgAlpha))
    }

    // 后台：绝对时间，统一橙色
    if (!homeMode) {
        return ExpireInfo(
            item.expirationTime,
            colors.urgent,
            colors.urgent.copy(alpha = colors.expireBgAlpha)
        )
    }

    val remain = exp - now
    val days = remain / 86_400_000L
    val hours = (remain % 86_400_000L) / 3_600_000L
    val minutes = (remain % 3_600_000L) / 60_000L
    val seconds = (remain % 60_000L) / 1_000L

    val text = if (days > 0L) {
        "剩余 ${days}天 ${hours}时${minutes}分${seconds}秒"
    } else {
        "剩余 ${hours}时${minutes}分${seconds}秒"
    }
    // 不足 1 小时告警（老版判断：hours < 1 && days == 0）
    val tone = if (days == 0L && hours < 1L) colors.urgent else colors.ok
    return ExpireInfo(text, tone, tone.copy(alpha = colors.expireBgAlpha))
}

/**
 * 顶部栏：标题绝对居中，左右两侧放动作
 *
 * 注意：标题和右侧动作区不能各用 weight(1f) 平分宽度——
 * 动作按钮多的时候右侧会被压缩，最后一个按钮直接被压成 0 宽（看不见也点不到）。
 * 所以这里：底层一个 Row（左侧入口 + 右侧动作按实际宽度排），标题叠在中间居中。
 */
@Composable
fun AppTopBar(
    title: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    titleInLeading: Boolean = false,
    showTitle: Boolean = true,
    /** 中间插槽（搜索框等）：占了标题的位置，标题不再绝对居中 */
    middle: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bg)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    Text(
                        text = "‹ 返回",
                        fontSize = 14.sp,
                        color = colors.text,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onBack() }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                } else if (leading != null) {
                    leading()
                } else {
                    Spacer(Modifier.width(8.dp))
                }

                // 标题靠左时：紧跟在左侧入口右边，不做绝对居中
                if (showTitle && titleInLeading) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                // 中间区域：搜索框等；有 middle 时标题不再绝对居中
                if (middle != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp, end = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        middle()
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    actions()
                }
            }

            // 标题叠在上层，绝对居中
            if (showTitle && !titleInLeading) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border)
        )
    }
}

/** 顶部栏上的文字按钮（内边距收窄，4 个按钮也能塞进一行） */
@Composable
fun TopBarAction(text: String, colors: AppColors, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = colors.text,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 8.dp)
    )
}

/**
 * 三条杠（汉堡）按钮
 *
 * 用 Canvas 自绘三条横线，不依赖字体里的 ☰ 符号（不同 ROM 字形不一致）。
 */
@Composable
fun HamburgerButton(colors: AppColors, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val stroke = 1.6.dp.toPx()
            val gap = (size.height - stroke * 3f) / 4f
            var y = gap
            repeat(3) {
                drawLine(
                    color = colors.text,
                    start = Offset(0f, y + stroke / 2f),
                    end = Offset(size.width, y + stroke / 2f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                y += gap + stroke
            }
        }
    }
}

/**
 * SS+ 卡片（复刻老版网站 / 老版 APP 的版式）
 *
 * 结构：
 * 1. 红色 Boss 名 + 灰色属性（属性1 + 属性2）
 * 2. 双列信息格：左「预计:X星 / 队员1 / 队员3」，右「车头:XXX / 队员2 / 队员4」
 * 3. 通栏倒计时条（绿 / 橙 / 红 / 蓝，浅色 10% 底、深色 20% 底）
 * 4. 底部分隔线
 */
@Composable
fun SSCard(
    item: SSItem,
    colors: AppColors,
    modifier: Modifier = Modifier,
    showAbsoluteTime: Boolean = false,
    now: Long = System.currentTimeMillis()
) {
    val exp = expireInfo(item, now, colors, homeMode = !showAbsoluteTime)
    val note = ConfigStore.formatNoteForDisplay(item.note)
    val expired = item.expireAt()?.let { it < now } == true

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.card)
            .then(if (expired) Modifier.alpha(0.5f) else Modifier)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        // ---------- 第一行：红色 Boss 名 + 灰色属性 ----------
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.bossType,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (note.isNotBlank()) {
                Text(
                    text = note,
                    fontSize = 12.sp,
                    color = colors.sub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp)
                )
            }
        }

        // ---------- 第二行：双列信息格 ----------
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                InfoCell("预计:${item.expectedStars}星", colors)
                if (item.member1.isNotBlank()) InfoCell("队员1:${item.member1}", colors)
                if (item.member3.isNotBlank()) InfoCell("队员3:${item.member3}", colors)
            }
            Column(modifier = Modifier.weight(1f)) {
                InfoCell("车头:${item.leader}", colors)
                if (item.member2.isNotBlank()) InfoCell("队员2:${item.member2}", colors)
                if (item.member4.isNotBlank()) InfoCell("队员4:${item.member4}", colors)
            }
        }

        // ---------- 第三行：通栏倒计时条 ----------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(exp.bg)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = exp.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = exp.tone,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // ---------- 底部分隔线 ----------
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(0.5.dp)
                .background(colors.border)
        )
    }
}

/** 卡片里的信息格（灰底小方块） */
@Composable
private fun InfoCell(text: String, colors: AppColors) {
    Box(
        modifier = Modifier
            .padding(bottom = 4.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(colors.infoBg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = colors.sub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 空态 */
@Composable
fun EmptyHint(text: String, colors: AppColors, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 14.sp, color = colors.sub)
    }
}

/** 带边框的卡片容器（后台/编辑页用） */
@Composable
fun BorderedCard(
    colors: AppColors,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

/** 关键词搜索：只匹配 Boss 名称和车头 */
fun filterByKeyword(items: List<SSItem>, keyword: String): List<SSItem> {
    val q = keyword.trim()
    if (q.isEmpty()) return items
    return items.filter {
        it.bossType.contains(q, ignoreCase = true) ||
                it.leader.contains(q, ignoreCase = true)
    }
}
