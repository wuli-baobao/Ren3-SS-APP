package com.lijiaren3.ss

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 导出：JSON / 图片(PNG)
 *
 * 导出后走系统分享（FileProvider 转 content://，Android 7+ 不能直接传 file://）。
 */
object Exporter {

    const val FORMAT_JSON = "json"
    const val FORMAT_PNG = "png"
    const val FORMAT_TEXT = "text"

    /** 导出并分享；返回生成的文件 */
    fun export(ctx: Context, items: List<SSItem>, format: String): Result<File> = runCatching {
        if (items.isEmpty()) throw RuntimeException("未选择任何数据")
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        if (!dir.exists()) dir.mkdirs()

        val ext = when (format) {
            FORMAT_JSON -> "json"
            else -> "png"
        }
        val out = File(dir, defaultFileName(ext))

        when (format) {
            FORMAT_JSON -> out.writeText(toJson(items), Charsets.UTF_8)
            else -> {
                val bmp = drawBitmap(ctx, items)
                FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
            }
        }
        share(ctx, out, format)
        out
    }

    private fun defaultFileName(ext: String): String =
        "SS+_" + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date()) + "." + ext

    // ---------- 文本清单（复制分享用） ----------

    /**
     * 单条文本的标题行
     *
     * 格式：`5星优子(强化抗火+愤怒)`
     * - 两个属性都是"无" → `5星优子`
     * - 只有一个属性 → `5星优子(强化抗火)`
     * - 两个都有 → `5星优子(强化抗火+愤怒)`
     */
    fun textTitle(item: SSItem): String {
        val (a1, a2) = ConfigStore.splitNoteToAttr(item.note)
        val attr = when {
            a1 == "无" && a2 == "无" -> ""
            a1 == "无" -> a2
            a2 == "无" -> a1
            else -> "$a1+$a2"
        }
        val head = "${item.expectedStars}星${item.bossType}"
        return if (attr.isEmpty()) head else "$head($attr)"
    }

    /** 单条文本的人员行：`车头，队员1，队员2，队员3，队员4`（空的自动跳过） */
    fun textPeople(item: SSItem): String =
        listOf(item.leader, item.member1, item.member2, item.member3, item.member4)
            .filter { it.isNotBlank() }
            .joinToString("，")

    /** 单条完整文本（两行） */
    fun buildTextItem(item: SSItem): String = textTitle(item) + "\n" + textPeople(item)

    /** 多条完整文本（条目之间空一行） */
    fun buildTextList(items: List<SSItem>): String =
        items.joinToString("\n\n") { buildTextItem(it) }

    private fun toJson(items: List<SSItem>): String {
        val sb = StringBuilder("[\n")
        items.forEachIndexed { index, it ->
            sb.append("  {")
            sb.append("\"id\":${it.id},")
            sb.append("\"boss_type\":\"${esc(it.bossType)}\",")
            sb.append("\"expected_stars\":\"${esc(it.expectedStars)}\",")
            sb.append("\"leader\":\"${esc(it.leader)}\",")
            sb.append("\"member1\":\"${esc(it.member1)}\",")
            sb.append("\"member2\":\"${esc(it.member2)}\",")
            sb.append("\"member3\":\"${esc(it.member3)}\",")
            sb.append("\"member4\":\"${esc(it.member4)}\",")
            sb.append("\"weight\":${it.weight},")
            sb.append("\"expiration_time\":\"${esc(it.expirationTime)}\",")
            sb.append("\"is_visible\":${it.isVisible},")
            sb.append("\"note\":\"${esc(it.note)}\"")
            sb.append("}")
            if (index < items.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("]")
        return sb.toString()
    }

    private fun esc(s: String): String = s
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")

    /** 把选中的数据画成一张长图 */
    private fun drawBitmap(ctx: Context, items: List<SSItem>): Bitmap {
        val width = 1080
        val pad = 48
        val rowH = 220
        val height = pad * 2 + items.size * rowH

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(android.graphics.Color.WHITE)

        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#111111")
            textSize = 44f
            typeface = Typeface.DEFAULT_BOLD
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#111111")
            textSize = 32f
            typeface = Typeface.DEFAULT
        }
        val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#888888")
            textSize = 28f
            typeface = Typeface.DEFAULT
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#ECECEC")
            strokeWidth = 2f
        }
        val exp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
        }

        var y = pad.toFloat()
        items.forEach { item ->
            canvas.drawText(item.bossType, pad.toFloat(), y, title)

            val info = expireInfo(item, System.currentTimeMillis(), AppColors.of(false))
            exp.color = info.tone.toArgb()
            canvas.drawText(info.text, (width - pad - 220).toFloat(), y, exp)

            y += 54f
            canvas.drawText("预计:${item.expectedStars}星   车头:${item.leader}", pad.toFloat(), y, body)

            val members = listOf(item.member1, item.member2, item.member3, item.member4).filter { it.isNotBlank() }
            if (members.isNotEmpty()) {
                y += 44f
                canvas.drawText("队员:" + members.joinToString("  "), pad.toFloat(), y, sub)
            }
            val note = ConfigStore.formatNoteForDisplay(item.note)
            if (note.isNotBlank()) {
                y += 40f
                canvas.drawText("备注:$note", pad.toFloat(), y, sub)
            }

            y += 40f
            canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, line)
            y += (rowH - (y - pad)).coerceAtLeast(60f)
        }

        return bmp
    }


    /** 系统分享 */
    private fun share(ctx: Context, file: File, format: String) {
        val mime = when (format) {
            FORMAT_JSON -> "application/json"
            else -> "image/png"
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "分享 SS+ 数据")
        if (ctx !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(chooser)
    }
}
