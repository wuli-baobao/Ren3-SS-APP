package com.ren3.ss

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 维护页：服务器开启维护后 APP 进不去，只能退出。
 */
@Composable
fun MaintenanceScreen(
    colors: AppColors,
    notice: String,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "维护中",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.text
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "服务器正在维护，请稍后再来。",
                fontSize = 14.sp,
                color = colors.sub
            )
            if (notice.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = notice,
                    fontSize = 14.sp,
                    color = colors.text
                )
            }
            Spacer(Modifier.height(30.dp))
            SolidButton("退出 APP", colors, Modifier.fillMaxWidth()) { onExit() }
        }
    }
}

/**
 * 启动公告弹窗：只在 APP 启动时出现；内容与本地缓存一致则不弹。
 */
@Composable
fun AnnounceDialog(
    colors: AppColors,
    text: String,
    onClose: () -> Unit
) {
    AppDialog(
        title = "公告",
        colors = colors,
        onDismiss = onClose,
        dismissOnBackPress = true,
        dismissOnClickOutside = true
    ) {
        Text(text = text, fontSize = 14.sp, color = colors.text)
        Spacer(Modifier.height(16.dp))
        GhostButton("知道了", colors, Modifier.fillMaxWidth()) { onClose() }
    }
}

/**
 * APK 更新弹窗
 *
 * - 强制更新：只能「立即更新」或退出 APP，弹窗关不掉
 * - 非强制：立即下载 / 去浏览器更新 / 稍后再说
 */
@Composable
fun UpdateDialog(
    colors: AppColors,
    state: AppState,
    myVersion: String,
    myVersionCode: Int = 0,
    downloading: Boolean,
    progress: Int,
    onDownload: () -> Unit,
    onBrowser: () -> Unit,
    onSkip: () -> Unit,
    onExit: () -> Unit
) {
    val versionText = buildString {
        append("当前版本 $myVersion")
        if (myVersionCode > 0) append("（$myVersionCode）")
        append("，最新版本 ${state.versionName}")
        if (state.versionCode > 0) append("（${state.versionCode}）")
    }

    AppDialog(
        title = "发现新版本",
        colors = colors,
        onDismiss = { if (!state.forceUpdate && !downloading) onSkip() },
        dismissOnBackPress = !state.forceUpdate,
        dismissOnClickOutside = false
    ) {
        Text(text = versionText, fontSize = 14.sp, color = colors.text)

        if (state.changelog.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "更新内容",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.sub
            )
            Spacer(Modifier.height(4.dp))
            Text(text = state.changelog, fontSize = 14.sp, color = colors.text)
        }

        Spacer(Modifier.height(18.dp))

        if (downloading) {
            Text(text = "正在下载… $progress%", fontSize = 13.sp, color = colors.sub)
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.border)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((progress.coerceIn(0, 100)) / 100f)
                        .fillMaxHeight()
                        .background(colors.accent)
                )
            }
        } else if (state.forceUpdate) {
            SolidButton("立即更新", colors, Modifier.fillMaxWidth()) { onDownload() }
            Spacer(Modifier.height(8.dp))
            GhostButton("退出 APP", colors, Modifier.fillMaxWidth()) { onExit() }
        } else {
            SolidButton("立即下载", colors, Modifier.fillMaxWidth()) { onDownload() }
            Spacer(Modifier.height(8.dp))
            GhostButton("去浏览器更新", colors, Modifier.fillMaxWidth()) { onBrowser() }
            Spacer(Modifier.height(8.dp))
            GhostButton("稍后再说", colors, Modifier.fillMaxWidth()) { onSkip() }
        }
    }
}
