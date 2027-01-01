package com.ren3.ss

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.core.view.WindowCompat

private enum class Screen { HOME, ADMIN, EDIT }

class MainActivity : ComponentActivity() {

    /** 每次回到前台 +1：用来让「忽略电池优化」这类状态在跳转系统设置后重新读取 */
    private var resumeTick by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 窗口底色跟着当前主题走，避免打开 APP 先闪一下白
        window.setBackgroundDrawable(ColorDrawable(AppColors.of(Prefs.isDark(this)).bg.toArgb()))
        setContent {
            var dark by remember { mutableStateOf(Prefs.isDark(this@MainActivity)) }
            SSPlusRoot(
                colors = AppColors.of(dark),
                isDark = dark,
                resumeTick = resumeTick,
                onToggleTheme = {
                    dark = !dark
                    Prefs.setDark(this@MainActivity, dark)
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

@Composable
private fun SSPlusRoot(
    colors: AppColors,
    isDark: Boolean,
    resumeTick: Int,
    onToggleTheme: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    // 退出整个 APP（维护页 / 强制更新时用）
    val activity = ctx as? Activity
    fun exitApp() {
        if (activity != null) {
            activity.finishAffinity()
        } else {
            ctx.startActivity(
                Intent(ctx, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            Runtime.getRuntime().exit(0)
        }
    }

    // 状态栏 / 导航栏跟随主题（浅色：浅底深字；深色：深底白字）
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            window.statusBarColor = colors.bg.toArgb()
            window.navigationBarColor = colors.bg.toArgb()
            val ctrl = WindowCompat.getInsetsController(window, view)
            ctrl.isAppearanceLightStatusBars = !isDark
            ctrl.isAppearanceLightNavigationBars = !isDark
        }
    }

    var screen by remember { mutableStateOf(Screen.HOME) }
    var visibleItems by remember { mutableStateOf<List<SSItem>>(emptyList()) }
    var allItems by remember { mutableStateOf<List<SSItem>>(emptyList()) }
    var editForm by remember { mutableStateOf(EditForm()) }
    var deleteTarget by remember { mutableStateOf<SSItem?>(null) }

    var showExportPick by remember { mutableStateOf(false) }
    var showExportFormat by remember { mutableStateOf(false) }
    var exportPicked by remember { mutableStateOf<List<SSItem>>(emptyList()) }
    var showSettings by remember { mutableStateOf(false) }
    var showConfig by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showTextList by remember { mutableStateOf(false) }
    var showSortPref by remember { mutableStateOf(false) }
    var showReminder by remember { mutableStateOf(false) }

    // ---------- APP 控制状态（维护 / 公告 / APK 更新） ----------
    var appState by remember { mutableStateOf(AppState()) }
    var showAnnounce by remember { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }
    /** 本次运行已选择「稍后再说」的版本名，不再重复弹 */
    var skippedVersion by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0) }
    val firstLoad = remember { mutableStateOf(true) }
    val myVersionName = remember {
        try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (e: Throwable) {
            ""
        }
    }

    /** 本机版本号（编译日 YYMMDD）；跟云端的比大小决定要不要提示更新 */
    val myVersionCode = remember {
        try {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
            code.toInt()
        } catch (e: Throwable) {
            0
        }
    }

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    // 通知权限申请（Android 13+ 需要运行时授权）
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            toast("已开启通知权限")
            Reminder.rescheduleAll(ctx, allItems)
        } else {
            toast("未授权通知，无法接收到期提醒")
        }
    }

    fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            toast("当前系统版本默认允许通知")
        }
    }

    /** 按设置里的排序偏好排序 */
    fun applySort(list: List<SSItem>): List<SSItem> = when (Prefs.sortPref(ctx)) {
        Prefs.SORT_WEIGHT -> list.sortedByDescending { it.weight }
        Prefs.SORT_EXPIRE -> list.sortedWith(compareBy { it.expireAt() ?: Long.MAX_VALUE })
        // 默认顺序：ID 小的排最上面
        else -> list.sortedBy { it.id }
    }

    /** 刷新列表：主页只显示「可见且未过期」，后台显示全部 */
    fun refresh(onSuccess: (() -> Unit)? = null) {
        scope.launch {
            ApiClient.list(ctx)
                .onSuccess { list ->
                    val sorted = applySort(list)
                    allItems = sorted
                    visibleItems = sorted.filter { it.isVisible == 1 && !it.isExpired() }
                    // 数据变化后重排到期提醒
                    Reminder.rescheduleAll(ctx, sorted)
                    onSuccess?.invoke()
                }
                .onFailure { e -> toast("刷新失败：${e.message ?: "网络异常"}") }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    // 拉取 APP 控制状态：每次回到前台都拉一次（维护状态要实时）
    LaunchedEffect(resumeTick) {
        fetchAppState(ctx)
            .onSuccess { st ->
                appState = st
                Prefs.setAppStateCache(ctx, st.toJson())

                // 维护中：不弹公告、不弹更新，只显示维护页
                if (st.maintenance) {
                    showAnnounce = false
                    showUpdate = false
                    return@onSuccess
                }

                // 公告只在启动时检查一次：云端内容与本地缓存一致就不弹
                if (firstLoad.value) {
                    firstLoad.value = false
                    if (st.announce.isNotBlank() && st.announce != Prefs.announceCache(ctx)) {
                        showAnnounce = true
                    }
                }

                // 版本检查：优先用版本号（YYMMDD）比大小；云端没填版本号时才退回比版本名
                // 本次已点过「稍后再说」的同一版本不再重复弹
                val tag = if (st.versionCode > 0) st.versionCode.toString() else st.versionName
                val newer = if (st.versionCode > 0) {
                    st.versionCode > myVersionCode
                } else {
                    st.versionName.isNotBlank() &&
                        compareVersionName(st.versionName, myVersionName) > 0
                }
                if (newer && st.apkUrl.isNotBlank() && tag != skippedVersion) {
                    showUpdate = true
                }
            }
            .onFailure {
                // 拉不到服务器就用本地缓存兜底（维护期间断网也能拦住）
                val cached = AppState.fromJson(Prefs.appStateCache(ctx))
                if (cached != null) {
                    appState = cached
                }
            }
    }

    // 返回键：编辑页回后台、后台回首页，首页才交给系统（退出 APP）
    BackHandler(enabled = screen != Screen.HOME) {
        screen = if (screen == Screen.EDIT) Screen.ADMIN else Screen.HOME
    }

    // 页面切换过渡：淡入 + 从右侧轻微滑入
    val enter = remember { Animatable(0f) }
    LaunchedEffect(screen) {
        enter.snapTo(0f)
        enter.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
    }

    // ---------- 导出 ----------
    fun doExport(items: List<SSItem>, format: String) {
        scope.launch {
            Exporter.export(ctx, items, format)
                .onSuccess { toast("已导出：${it.absolutePath}") }
                .onFailure { toast("导出失败：${it.message}") }
        }
    }

    // ---------- 当前页面 ----------
    // 外层铺满主题底色：切页淡入时露出的是主题色，不会闪出窗口白底
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
    if (appState.maintenance) {
        // 维护中：进不去，只能退出
        MaintenanceScreen(
            colors = colors,
            notice = appState.maintenanceNotice,
            onExit = { exitApp() }
        )
    } else {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = enter.value
                translationX = (1f - enter.value) * 48f
            }
    ) {
    when (screen) {
        Screen.HOME -> HomeScreen(
            items = visibleItems,
            colors = colors,
            isDark = isDark,
            onRefresh = {
                toast("刷新中...")
                refresh { toast("刷新成功") }
            },
            onOpenAdmin = { screen = Screen.ADMIN; refresh() },
            onExport = {
                exportPicked = allItems
                showExportPick = true
            },
            onHelp = { showHelp = true },
            onToggleTheme = { onToggleTheme() }
        )

        Screen.ADMIN -> AdminScreen(
            items = allItems,
            colors = colors,
            onBack = { screen = Screen.HOME },
            onAdd = {
                editForm = EditForm(
                    bossType = ConfigStore.bossTypes.firstOrNull() ?: "",
                    expectedStars = ConfigStore.stars.firstOrNull() ?: "",
                    attr1 = ConfigStore.attr1.firstOrNull() ?: "无",
                    attr2 = ConfigStore.attr2.firstOrNull() ?: "无"
                )
                screen = Screen.EDIT
            },
            onEdit = { item ->
                editForm = EditForm.from(item)
                screen = Screen.EDIT
            },
            onDelete = { item -> deleteTarget = item },
            onSettings = { showSettings = true }
        )

        Screen.EDIT -> EditScreen(
            form = editForm,
            colors = colors,
            ctx = ctx,
            onFormChange = { editForm = it },
            onBack = { screen = Screen.ADMIN },
            onSave = {
                if (editForm.bossType.isBlank() || editForm.expectedStars.isBlank() || editForm.leader.isBlank()) {
                    toast("请填写必填项")
                } else {
                    scope.launch {
                        ApiClient.save(ctx, editForm.toItem())
                            .onSuccess {
                                toast("已保存")
                                screen = Screen.ADMIN
                                refresh()
                            }
                            .onFailure { e -> toast("保存失败：${e.message}") }
                    }
                }
            },
            onDelete = if (editForm.id > 0L) {
                {
                    deleteTarget = allItems.firstOrNull { it.id == editForm.id }
                }
            } else {
                null
            }
        )

    }
    }
    }
    }

    // ---------- 弹窗 ----------
    if (showAnnounce) {
        // 弹出的同时把公告缓存到本地；下次云端内容一致就不会再弹
        LaunchedEffect(Unit) { Prefs.setAnnounceCache(ctx, appState.announce) }
        AnnounceDialog(
            colors = colors,
            text = appState.announce
        ) { showAnnounce = false }
    }

    if (showUpdate && !showAnnounce) {
        UpdateDialog(
            colors = colors,
            state = appState,
            myVersion = myVersionName,
            myVersionCode = myVersionCode,
            downloading = downloading,
            progress = downloadProgress,
            onDownload = {
                if (!downloading) {
                    scope.launch {
                        downloading = true
                        downloadProgress = 0
                        ApkUpdater.download(ctx, appState.apkUrl) { p -> downloadProgress = p }
                            .onSuccess { file ->
                                downloading = false
                                if (!ApkUpdater.install(ctx, file)) {
                                    // 还没拿到「安装未知应用」授权
                                    ApkUpdater.openInstallPermission(ctx)
                                    toast("请先允许「安装未知应用」，授权后再点立即下载")
                                }
                            }
                            .onFailure {
                                downloading = false
                                toast("下载失败：" + (it.message ?: "网络异常"))
                            }
                    }
                }
            },
            onBrowser = {
                ApkUpdater.openInBrowser(ctx, appState.apkUrl)
                showUpdate = false
            },
            onSkip = {
                showUpdate = false
                // 本次运行不再提示这个版本
                skippedVersion = if (appState.versionCode > 0) {
                    appState.versionCode.toString()
                } else {
                    appState.versionName
                }
            },
            onExit = { exitApp() }
        )
    }

    if (showExportPick) {
        ExportPickDialog(
            colors = colors,
            items = allItems,
            onCancel = { showExportPick = false },
            onConfirm = { picked ->
                showExportPick = false
                if (picked.isEmpty()) {
                    toast("未选择任何数据")
                } else {
                    exportPicked = picked
                    showExportFormat = true
                }
            }
        )
    }

    if (showExportFormat) {
        ExportFormatDialog(
            colors = colors,
            count = exportPicked.size,
            onCancel = { showExportFormat = false },
            onPick = { format ->
                showExportFormat = false
                if (format == Exporter.FORMAT_TEXT) {
                    // 文本清单不生成文件，改为弹窗展示 + 逐条复制
                    showTextList = true
                } else {
                    doExport(exportPicked, format)
                }
            }
        )
    }

    if (showSettings) {
        SettingsDialog(
            colors = colors,
            ctx = ctx,
            resumeTick = resumeTick,
            onClose = { showSettings = false },
            onConfig = { showSettings = false; showConfig = true },
            onSortPref = { showSettings = false; showSortPref = true },
            onReminder = { showSettings = false; showReminder = true },
            onNotifPermission = {
                if (notifGranted(ctx)) {
                    toast("通知权限已开启")
                } else {
                    requestNotifPermission()
                }
            },
            onBanner = {
                if (!openAppDetailSettings(ctx)) {
                    toast("无法跳转，请手动到系统设置里调整")
                }
            },
            onCheckUpdate = {
                showSettings = false          // 关掉设置弹窗,免得和更新弹窗叠着
                scope.launch {
                    toast("正在检查更新…")
                    fetchAppState(ctx)
                        .onSuccess { st ->
                            appState = st
                            Prefs.setAppStateCache(ctx, st.toJson())
                            val newer = st.apkUrl.isNotBlank() && (
                                if (st.versionCode > 0) {
                                    st.versionCode > myVersionCode
                                } else {
                                    st.versionName.isNotBlank() &&
                                        compareVersionName(st.versionName, myVersionName) > 0
                                }
                            )
                            if (newer) {
                                skippedVersion = ""      // 手动检查：清掉之前跳过的记录
                                showUpdate = true
                            } else {
                                toast("当前已是最新版本")
                            }
                        }
                        .onFailure {
                            toast("检查失败：" + (it.message ?: "网络异常"))
                        }
                }
            },
            onBatteryOpt = {
                try {
                    ctx.startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + ctx.packageName)
                        )
                    )
                } catch (e: Exception) {
                    toast("无法跳转，请手动设置")
                }
            }
        )
    }

    if (showConfig) {
        ConfigDialog(
            colors = colors,
            ctx = ctx,
            scope = scope,
            onClose = { showConfig = false },
            onToast = { toast(it) }
        )
    }

    if (showHelp) {
        HelpDialog(
            colors = colors,
            onClose = { showHelp = false }
        )
    }

    if (showReminder) {
        ReminderDialog(
            colors = colors,
            ctx = ctx,
            onClose = { showReminder = false },
            onToggle = { turnedOn ->
                Reminder.rescheduleAll(ctx, allItems)
                if (turnedOn && !notifGranted(ctx)) {
                    requestNotifPermission()
                }
            }
        )
    }

    if (showSortPref) {
        SortPrefDialog(
            colors = colors,
            current = Prefs.sortPref(ctx),
            onClose = { showSortPref = false },
            onPick = { value ->
                Prefs.setSortPref(ctx, value)
                showSortPref = false
                toast("已切换为" + sortPrefLabel(value))
                refresh()
            }
        )
    }

    if (showTextList) {
        TextListDialog(
            colors = colors,
            ctx = ctx,
            items = exportPicked,
            onClose = { showTextList = false },
            onToast = { toast(it) }
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            colors = colors,
            title = "删除",
            text = "确定要删除【${target.bossType} - ${target.leader}】这条记录吗？",
            onCancel = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    ApiClient.delete(ctx, target.id)
                        .onSuccess {
                            toast("已删除")
                            // 从编辑页删除的要退回后台页，别停在编辑页
                            screen = Screen.ADMIN
                            refresh()
                        }
                        .onFailure { e -> toast("删除失败：${e.message}") }
                }
            }
        )
    }
}

/* ================= 弹窗组件 ================= */

@Composable
private fun ExportPickDialog(
    colors: AppColors,
    items: List<SSItem>,
    onCancel: () -> Unit,
    onConfirm: (List<SSItem>) -> Unit
) {
    var checked by remember { mutableStateOf(items.indices.map { true }) }
    val scroll = rememberScrollState()

    AppDialog(title = "选择要导出的数据（默认全选）", colors = colors, onDismiss = onCancel) {
        Column(
            modifier = Modifier
                .height(320.dp)
                .verticalScroll(scroll)
        ) {
            items.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { checked = checked.toMutableList().also { it[index] = !it[index] } }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked.getOrElse(index) { false },
                        onCheckedChange = { v ->
                            checked = checked.toMutableList().also { it[index] = v }
                        }
                    )
                    Text(
                        "#${item.id} ${item.bossType} ${item.expectedStars}星 - ${item.leader}",
                        fontSize = 13.sp,
                        color = colors.text
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("反选", colors, Modifier.weight(1f)) {
                checked = checked.map { !it }
            }
            GhostButton("取消", colors, Modifier.weight(1f)) { onCancel() }
            PrimaryButton("确定", colors, Modifier.weight(1f)) {
                onConfirm(items.filterIndexed { index, _ -> checked.getOrElse(index) { false } })
            }
        }
    }
}

@Composable
private fun ExportFormatDialog(
    colors: AppColors,
    count: Int,
    onCancel: () -> Unit,
    onPick: (String) -> Unit
) {
    AppDialog(title = "选择导出格式（$count 条数据）", colors = colors, onDismiss = onCancel) {
        listOf(
            "文本清单·复制分享（推荐）" to Exporter.FORMAT_TEXT,
            "JSON（供备份使用）" to Exporter.FORMAT_JSON,
            "图片（PNG）（不推荐，暂未优化）" to Exporter.FORMAT_PNG
        ).forEach { (label, fmt) ->
            Text(
                text = label,
                fontSize = 14.sp,
                color = colors.text,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .clickable { onPick(fmt) }
                    .padding(vertical = 10.dp, horizontal = 6.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        GhostButton("取消", colors, Modifier.fillMaxWidth()) { onCancel() }
    }
}

@Composable
private fun SettingsDialog(
    colors: AppColors,
    ctx: Context,
    resumeTick: Int,
    onClose: () -> Unit,
    onConfig: () -> Unit,
    onSortPref: () -> Unit,
    onReminder: () -> Unit,
    onNotifPermission: () -> Unit,
    onBanner: () -> Unit,
    onCheckUpdate: () -> Unit,
    onBatteryOpt: () -> Unit
) {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    // key 用 resumeTick：从系统设置返回 APP 时重新读一次，状态才能立刻变
    val ignoring by remember(resumeTick) {
        mutableStateOf(pm.isIgnoringBatteryOptimizations(ctx.packageName))
    }
    val sortPref by remember(resumeTick) {
        mutableStateOf(Prefs.sortPref(ctx))
    }

    AppDialog(
        title = "设置",
        colors = colors,
        onDismiss = onClose,
        dismissOnBackPress = true,
        showCloseIcon = true
    ) {
        ClickableSetting("配置文件相关", colors) { onConfig() }
        ClickableSetting(
            "SS+排序偏好：" + sortPrefLabel(sortPref),
            colors
        ) { onSortPref() }
        ClickableSetting("SS+到期提醒", colors) { onReminder() }
        ClickableSetting(
            "通知权限：" + if (notifGranted(ctx)) "已授权" else "未授权",
            colors
        ) { onNotifPermission() }
        ClickableSetting(
            "横幅提醒：" + if (channelSilenced(ctx)) "已被改为静默，点此调整" else "正常",
            colors
        ) { onBanner() }
        ClickableSetting("检查更新", colors) { onCheckUpdate() }
        ClickableSetting(
            "忽略电池优化：" + if (ignoring) "是" else "否",
            colors
        ) { onBatteryOpt() }
    }
}

@Composable
private fun ClickableSetting(title: String, colors: AppColors, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 14.sp, color = colors.text, modifier = Modifier.weight(1f))
        Text("›", fontSize = 14.sp, color = colors.sub)
    }
}

@Composable
private fun ConfigDialog(
    colors: AppColors,
    ctx: Context,
    scope: kotlinx.coroutines.CoroutineScope,
    onClose: () -> Unit,
    onToast: (String) -> Unit
) {
    // 当前模式用 state：切换后上方的文字要立刻跟着变
    var source by remember { mutableStateOf(Prefs.configSource(ctx)) }
    var summary by remember { mutableStateOf("") }
    val scroll = rememberScrollState()

    fun loadLocal(): Result<String> {
        val cached = Prefs.readConfigFile(ctx).ifEmpty { Prefs.configJson(ctx) }
        if (cached.isEmpty()) return Result.failure(RuntimeException("本地无配置，请先下载"))
        return try {
            val obj = org.json.JSONObject(cached)
            ConfigStore.apply(obj)
            Result.success(ConfigStore.summary(obj).text)
        } catch (e: Exception) {
            Result.failure(RuntimeException("本地配置解析失败"))
        }
    }

    // 打开弹窗就按当前模式加载一次，Boss / 星数 / 属性数量一直显示
    LaunchedEffect(Unit) {
        if (source == Prefs.CFG_LOCAL) {
            loadLocal().onSuccess { summary = it }
        } else {
            ApiClient.config(ctx).onSuccess { obj ->
                ConfigStore.apply(obj)
                summary = ConfigStore.summary(obj).text
            }
        }
    }

    AppDialog(
        title = "配置文件来源",
        colors = colors,
        onDismiss = onClose,
        dismissOnBackPress = true,
        dismissOnClickOutside = true
    ) {
        // 内容可能超屏，加滚动，保证最下面的「下载到本地」能滑到
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(scroll)
        ) {
            Text(
                text = "当前模式：" + if (source == Prefs.CFG_LOCAL) "本地" else "云端",
                fontSize = 14.sp,
                color = colors.text
            )
            if (summary.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(summary, fontSize = 13.sp, color = colors.sub)
            }
            Spacer(Modifier.height(12.dp))

            GhostButton("使用本地", colors, Modifier.fillMaxWidth()) {
                source = Prefs.CFG_LOCAL
                Prefs.setConfigSource(ctx, Prefs.CFG_LOCAL)
                loadLocal()
                    .onSuccess {
                        summary = it
                        onToast("已切换到本地")
                    }
                    .onFailure { onToast(it.message ?: "本地配置加载失败") }
            }
            Spacer(Modifier.height(8.dp))
            GhostButton("使用云端", colors, Modifier.fillMaxWidth()) {
                source = Prefs.CFG_CLOUD
                Prefs.setConfigSource(ctx, Prefs.CFG_CLOUD)
                scope.launch {
                    ApiClient.config(ctx)
                        .onSuccess { obj ->
                            ConfigStore.apply(obj)
                            summary = ConfigStore.summary(obj).text
                            onToast("已切换到云端")
                        }
                        .onFailure { e -> onToast("云端失败：${e.message}") }
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton("下载到本地", colors, Modifier.fillMaxWidth()) {
                scope.launch {
                    ApiClient.config(ctx)
                        .onSuccess { obj ->
                            val json = obj.toString()
                            Prefs.writeConfigFile(ctx, json)
                            Prefs.setConfigJson(ctx, json)
                            ConfigStore.apply(obj)
                            val text = ConfigStore.summary(obj).text
                            summary = text
                            onToast("已下载 $text")
                        }
                        .onFailure { e -> onToast("下载失败：${e.message}") }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    colors: AppColors,
    title: String,
    text: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    AppDialog(title = title, colors = colors, onDismiss = onCancel) {
        Text(text, fontSize = 14.sp, color = colors.text)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("取消", colors, Modifier.weight(1f)) { onCancel() }
            PrimaryButton("确定", colors, Modifier.weight(1f)) { onConfirm() }
        }
    }
}

/* ================= 到期提醒 ================= */

/** SS+ 到期提醒：选档位，到点通知栏提醒 */
@Composable
private fun ReminderDialog(
    colors: AppColors,
    ctx: Context,
    onClose: () -> Unit,
    onToggle: (turnedOn: Boolean) -> Unit
) {
    var states by remember {
        mutableStateOf(Reminder.levels.indices.map { Reminder.enabled(ctx, it) })
    }

    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    val ignoring = pm.isIgnoringBatteryOptimizations(ctx.packageName)
    val scroll = rememberScrollState()

    AppDialog(
        title = "SS+ 到期提醒",
        colors = colors,
        onDismiss = onClose,
        dismissOnBackPress = true,
        dismissOnClickOutside = true
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(scroll)
        ) {
        Text(
            "打开后，SS+ 到达下面设定的时间会用通知栏提醒你。可以同时开多个。",
            fontSize = 13.sp,
            color = colors.sub
        )
        Spacer(Modifier.height(12.dp))

        // ---------- 所需权限提示 ----------
        Text(
            "所需权限（都开启才能正常收到提醒）",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.text
        )
        Spacer(Modifier.height(6.dp))
        PermRow("通知权限", if (notifGranted(ctx)) "已授权" else "未授权", colors)
        PermRow(
            "横幅提醒",
            if (channelSilenced(ctx)) "已被改为静默" else "正常",
            colors
        )
        PermRow("后台自启动", "需在系统设置里手动开启", colors)
        PermRow("忽略电池优化", if (ignoring) "是" else "否", colors)
        Spacer(Modifier.height(8.dp))
        Text(
            "· 横幅提醒：如不开启，只会在通知栏提醒，并不会弹窗提醒。",
            fontSize = 12.sp,
            color = colors.sub
        )
        Text(
            "· 后台自启动：如不开启，删除 APP 后台后并不会进行提醒（各手机品牌开启方式，请在帮助中的第六大条内查看）。",
            fontSize = 12.sp,
            color = colors.sub
        )
        Spacer(Modifier.height(14.dp))

        Reminder.levels.forEachIndexed { index, (_, label) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label + "到期提醒",
                    fontSize = 14.sp,
                    color = colors.text,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = states[index],
                    onCheckedChange = { v ->
                        states = states.toMutableList().also { it[index] = v }
                        Reminder.setEnabled(ctx, index, v)
                        onToggle(v)
                    }
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        GhostButton("关闭", colors, Modifier.fillMaxWidth()) { onClose() }
        }
    }
}

/** 权限提示的一行：名称 + 状态 */
@Composable
private fun PermRow(name: String, status: String, colors: AppColors) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, fontSize = 13.sp, color = colors.sub, modifier = Modifier.weight(1f))
        Text(status, fontSize = 13.sp, color = colors.text)
    }
}

/* ================= 排序偏好 ================= */

/** 排序偏好的显示名 */
private fun sortPrefLabel(value: String): String = when (value) {
    Prefs.SORT_WEIGHT -> "权重优先"
    Prefs.SORT_EXPIRE -> "到期优先"
    else -> "默认顺序"
}

@Composable
private fun SortPrefDialog(
    colors: AppColors,
    current: String,
    onClose: () -> Unit,
    onPick: (String) -> Unit
) {
    AppDialog(
        title = "SS+ 排序偏好",
        colors = colors,
        onDismiss = onClose,
        dismissOnBackPress = true
    ) {
        listOf(
            "默认顺序" to Prefs.SORT_DEFAULT,
            "权重优先" to Prefs.SORT_WEIGHT,
            "到期优先" to Prefs.SORT_EXPIRE
        ).forEach { (label, value) ->
            Text(
                text = if (value == current) "● $label" else "○ $label",
                fontSize = 14.sp,
                color = if (value == current) colors.text else colors.sub,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .clickable { onPick(value) }
                    .padding(vertical = 10.dp, horizontal = 6.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        GhostButton("取消", colors, Modifier.fillMaxWidth()) { onClose() }
    }
}

/* ================= 文本清单（复制分享） ================= */

/**
 * 文本清单弹窗
 *
 * 只能通过右上角叉关闭：返回键不关、点空白处也不关。
 * 每条数据后面带「复制」按钮，复制该条的文本清单。
 */
@Composable
private fun TextListDialog(
    colors: AppColors,
    ctx: Context,
    items: List<SSItem>,
    onClose: () -> Unit,
    onToast: (String) -> Unit
) {
    val scroll = rememberScrollState()

    AppDialog(
        title = "文本清单",
        colors = colors,
        onDismiss = onClose,
        dismissOnBackPress = false,
        dismissOnClickOutside = false,
        showCloseIcon = true
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 400.dp)
                .verticalScroll(scroll)
        ) {
            items.forEachIndexed { index, item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Exporter.textTitle(item),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.text
                        )
                        val people = Exporter.textPeople(item)
                        if (people.isNotEmpty()) {
                            Text(
                                text = people,
                                fontSize = 13.sp,
                                color = colors.sub
                            )
                        }
                    }
                    GhostButton("复制", colors) {
                        copyText(ctx, Exporter.buildTextItem(item))
                        onToast("已复制")
                    }
                }
                if (index < items.size - 1) {
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.border)
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

/** 复制纯文本到剪贴板 */
private fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("SS+ 文本清单", text))
}

/* ================= 使用教程 ================= */

@Composable
private fun HelpDialog(colors: AppColors, onClose: () -> Unit) {
    val scroll = rememberScrollState()

    AppDialog(title = "使用教程", colors = colors, onDismiss = onClose) {
        Column(
            modifier = Modifier
                .height(340.dp)
                .verticalScroll(scroll)
        ) {
            // 顶部声明
            HelpSection(
                "使用声明",
                listOf(
                    "本 APP 的全部数据都来自云端服务器，本地不长期缓存业务数据。",
                    "APP 不收集任何用户信息：不收集手机号、设备号、IMEI、位置、通讯录、相册等任何内容。",
                    "APP 不做用户行为统计分析，不含广告，也不会把你的操作记录上传到任何第三方。",
                    "你填写的数据只保存在云端服务器上；服务器地址已写死在 APP 内，APP 不会自行连接其它站点。",
                    "APP 会联网检查服务器上的维护状态、公告和最新版本，这些请求不记录任何与你的身份有关的信息。"
                ),
                colors
            )
            HelpSection(
                "一、首页",
                listOf(
                    "首页显示「可见且未过期」的 SS+ 数据。",
                    "卡片右侧是剩余时间倒计时，每秒跳动；不足 1 小时会标红提醒。",
                    "不设期限显示「无限」，过期显示「已过期」。",
                    "右上角依次是：导出、帮助、主题、刷新。",
                    "顶部搜索框可以按 Boss 名称或车头搜索，输关键词就只剩匹配的数据。"
                ),
                colors
            )
            HelpSection(
                "二、添加 / 编辑 / 删除",
                listOf(
                    "点左上角三条杠进入后台。",
                    "后台能看到全部数据（含隐藏与已过期）：点条目编辑，右下角「+」新增。",
                    "长按条目可删除，会弹出确认框。",
                    "必填项：Boss种类、预计星数、车头。",
                    "剩余时间按 天/时/分/秒 填写，四项都填 0 表示「无限期」。",
                    "输入框下面有 1天 / 7天 / 20天 快捷按钮，点一下直接设成该时间（不是往后加）。",
                    "不想动剩余时间就保持「不修改剩余时间」开启（默认就是开的）。",
                    "在编辑页点「删除」确认后，会自动回到后台页。"
                ),
                colors
            )
            HelpSection(
                "三、导出数据",
                listOf(
                    "点「导出」→ 勾选要导出的数据（默认全选，可反选）。",
                    "选择格式：JSON（供备份使用）/ 图片（PNG）/ 文本清单·复制分享（推荐）。",
                    "选「文本清单」会弹出一个清单，每条后面有「复制」按钮，可以直接粘到群里。",
                    "导出后可通过系统分享发到微信、QQ 等。"
                ),
                colors
            )
            HelpSection(
                "四、设置",
                listOf(
                    "配置文件：可从云端下载到本地使用，或在本地 / 云端之间切换。",
                    "SS+排序偏好：默认顺序（按 ID 从小到大）、权重优先、到期优先。",
                    "忽略电池优化：点一下跳到系统设置，避免 APP 被后台杀掉。",
                    "检查更新：手动查服务器上的新版本，之前跳过的更新可以在这里重新拉出来。",
                    "主题：默认深色，点首页右上角的「浅色 / 深色」即可切换。"
                ),
                colors
            )
            HelpSection(
                "五、到期提醒",
                listOf(
                    "后台「设置」→「SS+到期提醒」里可以打开提醒。",
                    "可选档位：剩余 1 天、剩余 12 小时、剩余 1 小时、剩余 30 分钟，可同时开多个。",
                    "到达设定时间就会在通知栏弹出提醒，点通知可以回到 APP。",
                    "需要系统通知权限，第一次打开开关时会自动向你申请；也可以在设置里点「通知权限」单独开启。",
                    "如果只在通知栏静静躺着、不弹横幅，去设置里点「横幅提醒」调整通知显示方式。",
                    "删除APP后台后收不到提醒的话，需要开启自启动，各品牌的开启方式见下面第六大条。"
                ),
                colors
            )
            HelpSection(
                "六、各品牌自启动开启方式",
                listOf(
                    "小米 / Redmi：设置 → 应用设置 → 应用管理 → 找到 SS+ → 自启动 → 开启。",
                    "华为 / 荣耀：设置 → 应用 → 应用启动管理 → SS+。",
                    "OPPO / 一加：设置 → 电池 → 应用耗电管理（后台运行权限）→ SS+。",
                    "vivo / iQOO：设置 → 电池 → 后台高耗电 / 自启动管理 → SS+。",
                    "三星：设置 → 电池 → 后台使用限制 → 允许 SS+ 一直运行。",
                    "魅族：设置 → 权限管理 → 后台管理 → SS+。",
                    "按照上方操作后，最后统一归于把「自动管理」关闭、切换为「手动管理」，然后开启「允许自启动」「允许关联启动」「允许后台运行」三项。"
                ),
                colors
            )
        }
        Spacer(Modifier.height(12.dp))
        GhostButton("知道了", colors, Modifier.fillMaxWidth()) { onClose() }
    }
}

@Composable
private fun HelpSection(title: String, lines: List<String>, colors: AppColors) {
    Text(
        text = title,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.text
    )
    lines.forEach {
        Text(
            text = "· $it",
            fontSize = 13.sp,
            color = colors.sub,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
    Spacer(Modifier.height(14.dp))
}
