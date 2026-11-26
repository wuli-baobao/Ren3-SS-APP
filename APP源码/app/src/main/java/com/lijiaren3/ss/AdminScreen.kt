package com.lijiaren3.ss

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 后台管理页
 *
 * - 列表展示全部数据（含隐藏项、已过期项）
 * - 点条目 → 编辑；长按 → 确认删除
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdminScreen(
    items: List<SSItem>,
    colors: AppColors,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (SSItem) -> Unit,
    onDelete: (SSItem) -> Unit,
    onSettings: () -> Unit
) {
    val listState = rememberLazyListState()
    // 关键词搜索：只匹配 Boss 名称和车头
    var keyword by remember { mutableStateOf("") }
    val shown = filterByKeyword(items, keyword)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        AppTopBar(
            title = "SS+ 后台管理",
            colors = colors,
            onBack = onBack,
            titleInLeading = true,
            middle = {
                SearchField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    colors = colors
                )
            },
            actions = {
                TopBarAction("设置", colors, onSettings)
            }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (shown.isEmpty()) {
                EmptyHint(
                    if (keyword.isBlank()) "暂无数据或网络异常" else "没有匹配的数据",
                    colors,
                    Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(shown, key = { it.id }, contentType = { "ss_admin" }) { item ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onEdit(item) },
                                    onLongClick = { onDelete(item) }
                                )
                        ) {
                            SSCard(item = item, colors = colors, showAbsoluteTime = true)
                        }
                    }
                }
                SelfScrollbar(
                    state = listState,
                    colors = colors,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 2.dp)
                        .fillMaxHeight()
                )
            }

            // 新增按钮
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.accent)
                    .combinedClickable(onClick = onAdd)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Text("+ 新增", fontSize = 14.sp, color = colors.accentText)
            }
        }
    }
}
