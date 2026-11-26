package com.lijiaren3.ss

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 编辑表单的状态 */
data class EditForm(
    val id: Long = 0L,
    val bossType: String = "",
    val expectedStars: String = "",
    val leader: String = "",
    val member1: String = "",
    val member2: String = "",
    val member3: String = "",
    val member4: String = "",
    val weight: String = "0",
    val attr1: String = "无",
    val attr2: String = "无",
    val visible: Boolean = true,
    val days: String = "0",
    val hours: String = "0",
    val minutes: String = "0",
    val seconds: String = "0",
    /** 开启则不改动到期时间（仅编辑已有数据时可用） */
    val noExpireChange: Boolean = true,
    /** 原到期时间，勾选「不修改」时原样带回 */
    val originalExpire: String = ""
) {
    companion object {
        fun from(item: SSItem): EditForm {
            val (a1, a2) = ConfigStore.splitNoteToAttr(item.note)
            val exp = item.expireAt()
            val remain = if (exp != null) (exp - System.currentTimeMillis()).coerceAtLeast(0L) else 0L
            return EditForm(
                id = item.id,
                bossType = item.bossType,
                expectedStars = item.expectedStars,
                leader = item.leader,
                member1 = item.member1,
                member2 = item.member2,
                member3 = item.member3,
                member4 = item.member4,
                weight = item.weight.toString(),
                attr1 = a1,
                attr2 = a2,
                visible = item.isVisible == 1,
                days = (remain / 86_400_000L).toString(),
                hours = ((remain % 86_400_000L) / 3_600_000L).toString(),
                minutes = ((remain % 3_600_000L) / 60_000L).toString(),
                seconds = ((remain % 60_000L) / 1_000L).toString(),
                noExpireChange = true,
                originalExpire = item.expirationTime
            )
        }
    }
}

/** 表单 → 数据 */
fun EditForm.toItem(): SSItem {
    val expire = when {
        // 开关开着 → 一律保留原到期时间；关掉才用输入框里的时间
        noExpireChange && id > 0L -> originalExpire
        else -> {
            val d = days.toIntOrNull() ?: 0
            val h = hours.toIntOrNull() ?: 0
            val m = minutes.toIntOrNull() ?: 0
            val s = seconds.toIntOrNull() ?: 0
            if (d == 0 && h == 0 && m == 0 && s == 0) {
                ""   // 0 = 无限期
            } else {
                DateUtil.formatDateTime(DateUtil.nowPlus(d, h, m, s))
            }
        }
    }
    return SSItem(
        id = id,
        bossType = bossType,
        expectedStars = expectedStars,
        leader = leader,
        member1 = member1,
        member2 = member2,
        member3 = member3,
        member4 = member4,
        weight = weight.toIntOrNull() ?: 0,
        expirationTime = expire,
        isVisible = if (visible) 1 else 0,
        note = ConfigStore.combineAttrToNote(attr1, attr2)
    )
}

/** 编辑 / 新增页 */
@Composable
fun EditScreen(
    form: EditForm,
    colors: AppColors,
    ctx: Context,
    onFormChange: (EditForm) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val scroll = rememberScrollState()

    // 下拉选项：进编辑页时按当前来源加载配置（老版 EditActivity 也是这么做的）
    // 用 state 存一份，加载完重组一次，下拉框才拿得到选项
    var bossOptions by remember { mutableStateOf(ConfigStore.bossTypes) }
    var starOptions by remember { mutableStateOf(ConfigStore.stars) }
    var attr1Options by remember { mutableStateOf(ConfigStore.attr1) }
    var attr2Options by remember { mutableStateOf(ConfigStore.attr2) }

    LaunchedEffect(Unit) {
        val obj = loadConfigJson(ctx)
        if (obj != null) {
            ConfigStore.apply(obj)
            bossOptions = ConfigStore.bossTypes
            starOptions = ConfigStore.stars
            attr1Options = ConfigStore.attr1
            attr2Options = ConfigStore.attr2
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        AppTopBar(
            title = if (form.id > 0) "编辑 SS+" else "新增 SS+",
            colors = colors,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            LabeledDropdown(
                label = "Boss 种类 *",
                options = bossOptions,
                selected = form.bossType,
                colors = colors
            ) { onFormChange(form.copy(bossType = it)) }

            Spacer(Modifier.height(10.dp))
            LabeledDropdown(
                label = "预计星数 *",
                options = starOptions,
                selected = form.expectedStars,
                colors = colors
            ) { onFormChange(form.copy(expectedStars = it)) }

            Spacer(Modifier.height(10.dp))
            AppTextField(form.leader, { onFormChange(form.copy(leader = it)) }, "车头 *", colors)
            Spacer(Modifier.height(10.dp))
            AppTextField(form.member1, { onFormChange(form.copy(member1 = it)) }, "队员1", colors)
            Spacer(Modifier.height(10.dp))
            AppTextField(form.member2, { onFormChange(form.copy(member2 = it)) }, "队员2", colors)
            Spacer(Modifier.height(10.dp))
            AppTextField(form.member3, { onFormChange(form.copy(member3 = it)) }, "队员3", colors)
            Spacer(Modifier.height(10.dp))
            AppTextField(form.member4, { onFormChange(form.copy(member4 = it)) }, "队员4", colors)

            Spacer(Modifier.height(10.dp))
            AppTextField(form.weight, { onFormChange(form.copy(weight = it)) }, "权重（越大越靠前）", colors)

            Spacer(Modifier.height(16.dp))
            Text("备注（属性1 + 属性2）", fontSize = 13.sp, color = colors.sub)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                LabeledDropdown(
                    label = "属性1",
                    options = attr1Options,
                    selected = form.attr1,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                ) { onFormChange(form.copy(attr1 = it)) }
                LabeledDropdown(
                    label = "属性2",
                    options = attr2Options,
                    selected = form.attr2,
                    colors = colors,
                    modifier = Modifier.weight(1f)
                ) { onFormChange(form.copy(attr2 = it)) }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("显示", fontSize = 14.sp, color = colors.text, modifier = Modifier.weight(1f))
                Switch(checked = form.visible, onCheckedChange = { onFormChange(form.copy(visible = it)) })
            }

            // 编辑已有数据时才有这一项：跟「显示」同款开关
            if (form.id > 0L) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("不修改剩余时间", fontSize = 14.sp, color = colors.text)
                        Text(
                            "（默认开启，修改时间则关闭）",
                            fontSize = 12.sp,
                            color = colors.sub
                        )
                    }
                    Switch(
                        checked = form.noExpireChange,
                        onCheckedChange = { onFormChange(form.copy(noExpireChange = it)) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("剩余时间（填 0 = 无限）", fontSize = 13.sp, color = colors.sub)
            Text("例如：1日 2时 30分 0秒 = 1天2小时30分钟后到期", fontSize = 12.sp, color = colors.sub)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                AppTextField(form.days, { onFormChange(form.copy(days = it.filter(Char::isDigit), noExpireChange = false)) }, "天", colors, Modifier.weight(1f))
                AppTextField(form.hours, { onFormChange(form.copy(hours = it.filter(Char::isDigit), noExpireChange = false)) }, "时", colors, Modifier.weight(1f))
                AppTextField(form.minutes, { onFormChange(form.copy(minutes = it.filter(Char::isDigit), noExpireChange = false)) }, "分", colors, Modifier.weight(1f))
                AppTextField(form.seconds, { onFormChange(form.copy(seconds = it.filter(Char::isDigit), noExpireChange = false)) }, "秒", colors, Modifier.weight(1f))
            }

            // 快捷时间：直接设成该时间（不是在现有时间上往后加）
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                listOf(1, 7, 20).forEach { d ->
                    GhostButton("${d}天", colors, Modifier.weight(1f)) {
                        // 设置时间的同时关闭「不修改剩余时间」，让新时间真正生效
                        onFormChange(
                            form.copy(
                                days = d.toString(),
                                hours = "0",
                                minutes = "0",
                                seconds = "0",
                                noExpireChange = false
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }

        // ---------- 底部固定按钮条（照老版：不在滚动区里） ----------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
        ) {
            if (onDelete != null) {
                SolidButton(
                    text = "删除",
                    colors = colors,
                    modifier = Modifier.weight(1f),
                    background = colors.danger
                ) { onDelete() }
            }
            SolidButton(
                text = "保存",
                colors = colors,
                modifier = Modifier.weight(1f)
            ) { onSave() }
        }
    }
}

/**
 * 按当前配置来源加载配置 JSON
 *
 * 云端优先；云端失败回落到本地缓存文件（老版 DataStore.loadConfig 的逻辑）。
 */
private suspend fun loadConfigJson(ctx: Context): org.json.JSONObject? {
    if (Prefs.configSource(ctx) == Prefs.CFG_CLOUD) {
        val r = ApiClient.config(ctx)
        if (r.isSuccess) return r.getOrNull()
    }
    val cached = Prefs.readConfigFile(ctx).ifEmpty { Prefs.configJson(ctx) }
    if (cached.isBlank()) return null
    return try {
        org.json.JSONObject(cached)
    } catch (e: Exception) {
        null
    }
}
