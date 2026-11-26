package com.lijiaren3.ss

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * SS+ 到期提醒
 *
 * 可选档位（剩余时间）：1 天 / 12 小时 / 1 小时 / 30 分钟。
 * 到达档位时用通知栏提醒；数据变化或开关变化后重新排期。
 */
object Reminder {

    const val CHANNEL_ID = "ss_expiry_reminder"
    const val CHANNEL_NAME = "SS+ 到期提醒"

    private const val PREFS = "ss_reminder"
    private const val KEY_SCHEDULED_IDS = "scheduled_ids"

    const val ACTION_REMIND = "com.lijiaren3.ss.action.REMIND"

    /** 档位：剩余毫秒数 → 显示名 */
    val levels = listOf(
        24L * 3600_000L to "剩余 1 天",
        12L * 3600_000L to "剩余 12 小时",
        1L * 3600_000L to "剩余 1 小时",
        30L * 60_000L to "剩余 30 分钟"
    )

    // ---------- 开关 ----------

    fun enabled(ctx: Context, index: Int): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("lvl_$index", false)

    fun setEnabled(ctx: Context, index: Int, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean("lvl_$index", on).apply()
    }

    fun anyEnabled(ctx: Context): Boolean = levels.indices.any { enabled(ctx, it) }

    // ---------- 排期 ----------

    /** 数据或开关变化后整体重排：先清掉旧的，再排新的 */
    fun rescheduleAll(ctx: Context, items: List<SSItem>) {
        cancelAll(ctx)
        items.forEach { schedule(ctx, it) }
        saveScheduledIds(ctx, items.map { it.id })
    }

    /** 给一条数据排闹钟 */
    fun schedule(ctx: Context, item: SSItem) {
        val exp = item.expireAt() ?: return
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        levels.forEachIndexed { index, (threshold, _) ->
            if (!enabled(ctx, index)) return@forEachIndexed
            val triggerAt = exp - threshold
            if (triggerAt <= now) return@forEachIndexed   // 已经过了这个档位
            val pi = alarmIntent(ctx, item, index)
            try {
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                    // 没有精确闹钟权限时退化成非精确
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    private fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        scheduledIds(ctx).forEach { id ->
            levels.indices.forEach { index ->
                am.cancel(alarmIntent(ctx, SSItem(id = id), index))
            }
        }
    }

    private fun scheduledIds(ctx: Context): List<Long> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SCHEDULED_IDS, "") ?: ""
        return raw.split(',').mapNotNull { it.trim().toLongOrNull() }
    }

    private fun saveScheduledIds(ctx: Context, ids: List<Long>) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SCHEDULED_IDS, ids.joinToString(",")).apply()
    }

    private fun alarmIntent(ctx: Context, item: SSItem, index: Int): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            putExtra(EXTRA_ID, item.id)
            putExtra(EXTRA_LEVEL, index)
            putExtra(EXTRA_BOSS, item.bossType)
            putExtra(EXTRA_STARS, item.expectedStars)
            putExtra(EXTRA_LEADER, item.leader)
            putExtra(EXTRA_NOTE, item.note)
        }
        return PendingIntent.getBroadcast(
            ctx,
            requestCode(item.id, index),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCode(id: Long, index: Int): Int = (id * 10 + index).toInt()

    // ---------- 通知 ----------

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH)
        ch.description = "SS+ 到期前的提醒"
        // 只要横幅，不出声、不震动、不闪灯
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.enableLights(false)
        nm.createNotificationChannel(ch)
    }

    /** 发一条到期提醒通知 */
    fun notify(
        ctx: Context,
        id: Long,
        stars: String,
        boss: String,
        leader: String,
        note: String,
        levelLabel: String
    ) {
        createChannel(ctx)

        val attr = ConfigStore.formatNoteForDisplay(note)
        val title = buildString {
            append(stars).append("星").append(boss)
            if (attr.isNotEmpty()) append("(").append(attr).append(")")
        }
        val text = "$levelLabel    车头:$leader"

        val pi = PendingIntent.getActivity(
            ctx,
            id.toInt(),
            Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // API<26 走 priority，API26+ 由渠道 importance 决定能否弹横幅
            // 不设 DEFAULT_ALL，避免带出声音和振动
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        try {
            NotificationManagerCompat.from(ctx).notify(id.toInt(), notification)
        } catch (e: SecurityException) {
            // 没给通知权限，发不出去，忽略
        }
    }

    const val EXTRA_ID = "id"
    const val EXTRA_LEVEL = "level"
    const val EXTRA_BOSS = "boss"
    const val EXTRA_STARS = "stars"
    const val EXTRA_LEADER = "leader"
    const val EXTRA_NOTE = "note"
}

/** 到点触发 → 发通知 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(Reminder.EXTRA_ID, 0L)
        val level = intent.getIntExtra(Reminder.EXTRA_LEVEL, 0)
        val label = Reminder.levels.getOrNull(level)?.second ?: "即将到期"
        Reminder.notify(
            context,
            id,
            intent.getStringExtra(Reminder.EXTRA_STARS) ?: "",
            intent.getStringExtra(Reminder.EXTRA_BOSS) ?: "",
            intent.getStringExtra(Reminder.EXTRA_LEADER) ?: "",
            intent.getStringExtra(Reminder.EXTRA_NOTE) ?: "",
            label
        )
    }
}

/** 是否已拿到通知权限 */
fun notifGranted(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 33) {
        return ContextCompat.checkSelfPermission(
            ctx,
            "android.permission.POST_NOTIFICATIONS"
        ) == PackageManager.PERMISSION_GRANTED
    }
    return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
}

/** 跳到本应用的系统详情页：通知、横幅、电池、后台运行都在这里 */
fun openAppDetailSettings(ctx: Context): Boolean = try {
    ctx.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:" + ctx.packageName)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
    true
} catch (e: Exception) {
    false
}

/**
 * 通知渠道有没有被系统（或用户）降级成静默
 *
 * 被降级后通知只会静静躺在通知栏，不会以横幅形式弹出来。
 */
fun channelSilenced(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 26) return false
    val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val ch = nm.getNotificationChannel(Reminder.CHANNEL_ID) ?: return false
    return ch.importance < NotificationManager.IMPORTANCE_HIGH
}
