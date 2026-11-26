package com.lijiaren3.ss

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 主页：SS+ 列表
 *
 * 倒计时每秒刷新一次：用一个每秒自增的状态作为「现在时间」，
 * 每秒重算一次剩余时间即可。
 */
@Composable
fun HomeScreen(
    items: List<SSItem>,
    colors: AppColors,
    isDark: Boolean,
    onRefresh: () -> Unit,
    onOpenAdmin: () -> Unit,
    onExport: () -> Unit,
    onHelp: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val listState = rememberLazyListState()
    var tick by remember { mutableStateOf(0L) }
    // 关键词搜索：只匹配 Boss 名称和车头
    var keyword by remember { mutableStateOf("") }
    val shown = filterByKeyword(items, keyword)

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            tick++
        }
    }
    // 读一次 tick，触发每秒重绘（倒计时秒级跳动）
    val now = remember(tick) { System.currentTimeMillis() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        AppTopBar(
            title = "首页",
            colors = colors,
            showTitle = false,
            leading = { HamburgerButton(colors, onOpenAdmin) },
            middle = {
                SearchField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    colors = colors
                )
            },
            actions = {
                TopBarAction("导出", colors, onExport)
                TopBarAction("帮助", colors, onHelp)
                TopBarAction(if (isDark) "深色" else "浅色", colors, onToggleTheme)
                TopBarAction("刷新", colors, onRefresh)
            }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (shown.isEmpty()) {
                EmptyHint(
                    if (keyword.isBlank()) "暂无 SS+ 数据" else "没有匹配的 SS+ 数据",
                    colors,
                    Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(shown, key = { it.id }, contentType = { "ss_item" }) { item ->
                        SSCard(item = item, colors = colors, now = now)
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
        }
    }
}
