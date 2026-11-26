package com.lijiaren3.ss

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 通用 UI 组件
 *
 * 约定（沿用本项目沉淀的写法）：
 * - 弹窗自写，不用 Material3 AlertDialog（内容长会被截断）
 * - 滚动条自绘（Material3 1.1.x 没有官方 Scrollbar 组件）
 * - 颜色全部手写十六进制，不走 MaterialTheme.colorScheme
 */

/** 自绘滚动条：thumb 可拖动，拖动时用 scrollToItem 跟随 */
@Composable
fun SelfScrollbar(
    state: LazyListState,
    colors: AppColors,
    modifier: Modifier = Modifier,
    trackWidth: Dp = 4.dp
) {
    val density = LocalDensity.current
    val total = state.layoutInfo.totalItemsCount
    val visible = state.layoutInfo.visibleItemsInfo.size

    if (total <= visible || total == 0) return

    val scope = rememberCoroutineScope()
    var dragJob by remember { mutableStateOf<Job?>(null) }
    var trackHeightPx by remember { mutableStateOf(0f) }
    val trackHeightState by rememberUpdatedState(trackHeightPx)

    val firstIndex = state.firstVisibleItemIndex
    val firstOffset = state.firstVisibleItemScrollOffset

    Box(
        modifier = modifier
            .width(trackWidth)
            .onSizeChanged { trackHeightPx = it.height.toFloat() }
            .background(colors.border, RoundedCornerShape(2.dp))
    ) {
        // 用首个可见项的高度作为平均行高估算
        val avgItemPx = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.toFloat() ?: 80f
        val visibleRatio = (visible.toFloat() / total).coerceIn(0.05f, 1f)

        val trackPx = trackHeightPx
        val thumbPx = (trackPx * visibleRatio).coerceAtLeast(with(density) { 28.dp.toPx() })
        val maxScroll = (total - visible).coerceAtLeast(1)
        val progress = ((firstIndex + (if (avgItemPx > 0) firstOffset / avgItemPx else 0f)) / maxScroll)
            .coerceIn(0f, 1f)
        val thumbTopPx = progress * (trackPx - thumbPx).coerceAtLeast(0f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(with(density) { thumbPx.toDp() })
                .offset(y = with(density) { thumbTopPx.toDp() })
                .background(colors.sub.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { },
                        onDrag = { change, _ ->
                            change.consume()
                            // 每次拖动先取消上一个滚动 Job，避免多个协程互相竞争导致抖动
                            dragJob?.cancel()
                            dragJob = scope.launch {
                                val h = trackHeightState
                                if (h <= 0f) return@launch
                                val ratio = (change.position.y / h).coerceIn(0f, 1f)
                                val target = (ratio * maxScroll).roundToInt().coerceIn(0, maxScroll)
                                state.scrollToItem(target)
                            }
                        }
                    )
                }
        )
    }
}

/** 自写弹窗：Dialog + Surface，点外面是否关闭、返回键是否关闭由调用方决定 */
@Composable
fun AppDialog(
    title: String,
    colors: AppColors,
    onDismiss: () -> Unit,
    dismissOnBackPress: Boolean = false,
    dismissOnClickOutside: Boolean = false,
    showCloseIcon: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside
        )
    ) {
        Surface(
            color = colors.card,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
        ) {
            // 上下留白多一点，内容多的时候不挤
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.text,
                        modifier = Modifier.weight(1f)
                    )
                    // 右上角叉：点一下关闭弹窗
                    if (showCloseIcon) {
                        Text(
                            text = "✕",
                            fontSize = 16.sp,
                            color = colors.sub,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onDismiss() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                content()
            }
        }
    }
}

/** 主按钮（黑底白字） */
@Composable
fun PrimaryButton(
    text: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) colors.accent else colors.border)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) colors.accentText else colors.sub
        )
    }
}

/** 实心按钮（可指定底色）：老版的删除/保存都是红底白字，固定在页面底部 */
@Composable
fun SolidButton(
    text: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    background: Color = colors.primary,
    foreground: Color = Color(0xFFFFFFFF),
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = foreground
        )
    }
}

/** 次按钮（描边） */
@Composable
fun GhostButton(
    text: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) colors.text else colors.sub
        )
    }
}

/** 表单输入框 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = placeholder?.let { { Text(it, fontSize = 13.sp, color = colors.sub) } },
        singleLine = singleLine,
        textStyle = androidx.compose.ui.text.TextStyle(
            fontSize = 14.sp,
            color = colors.text
        ),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.border,
            focusedLabelColor = colors.accent,
            unfocusedLabelColor = colors.sub,
            cursorColor = colors.accent,
            focusedTextColor = colors.text,
            unfocusedTextColor = colors.text,
            focusedContainerColor = colors.field,
            unfocusedContainerColor = colors.field
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * 下拉选择（自绘）
 *
 * 不用 OutlinedTextField：它内部是真正的输入框，会把点击事件吃掉，
 * 导致外面挂的 clickable 收不到、下拉菜单弹不出来。
 * 所以这里自己画框 + 画文字，用 DropdownMenu 承载选项。
 */
@Composable
fun LabeledDropdown(
    label: String,
    options: Array<String>,
    selected: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.field)
                .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(label, fontSize = 12.sp, color = colors.sub, maxLines = 1)
            Text(
                text = selected.ifBlank { "请选择" },
                fontSize = 14.sp,
                color = if (selected.isBlank()) colors.sub else colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(colors.card)
        ) {
            if (options.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("（暂无配置）", fontSize = 14.sp, color = colors.sub) },
                    onClick = { expanded = false }
                )
            }
            options.forEach { opt ->
                DropdownMenuItem(
                    text = {
                        Text(
                            opt,
                            fontSize = 14.sp,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * 搜索框（自绘）
 *
 * 用 BasicTextField 而不是 OutlinedTextField，样式跟项目其它控件保持一致。
 */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    colors: AppColors,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索 Boss / 车头"
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.field)
            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontSize = 13.sp,
                color = colors.sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(
                fontSize = 14.sp,
                color = colors.text
            ),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** 小圆点/标签 */
@Composable
fun Chip(text: String, colors: AppColors, modifier: Modifier = Modifier, tone: Color? = null) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tone ?: colors.chip)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 12.sp, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 一行文字 + 右侧内容 */
@Composable
fun SettingRow(
    title: String,
    colors: AppColors,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            fontSize = 14.sp,
            color = colors.text,
            modifier = Modifier.weight(1f)
        )
        trailing()
    }
}
