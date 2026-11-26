package com.lijiaren3.ss

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 家族站接口客户端
 *
 * 手写 HttpURLConnection，不引入 Retrofit / OkHttp；
 * 所有请求放 Dispatchers.IO，禁止主线程调用。
 */
object ApiClient {

    /**
     * 接口密钥 —— ⚠️ **开源版请改成你自己的**。
     * 必须与网站端 `db_config.php` 的环境变量 `SS_API_KEY` 完全一致。
     * 生成方法：`openssl rand -hex 16`  → 详见《使用说明.md》
     */
    const val API_KEY = "在此填入你自己的接口密钥"

    /**
     * 站点根地址 —— ⚠️ **开源版请改成你自己的**。
     * 填域名即可，不要带结尾斜杠，例如 `https://example.com`
     */
    const val DEFAULT_BASE = "https://你的域名"

    private const val TIMEOUT = 8000

    /** 站点根地址 */
    fun base(ctx: Context): String = DEFAULT_BASE

    /**
     * 配置检查：还留着占位符就直接给出明确提示，
     * 否则用户只会看到「Unable to resolve host」之类看不懂的错。
     */
    private fun checkConfigured() {
        if (DEFAULT_BASE.contains("你的域名") || API_KEY.contains("填入")) {
            throw RuntimeException(
                "尚未配置服务器地址或接口密钥。\n" +
                "请打开 app/src/main/java/com/lijiaren3/ss/ApiClient.kt，\n" +
                "填写 API_KEY 与 DEFAULT_BASE 两行。详见《使用说明.md》。"
            )
        }
    }

    // ---------- HTTP 底层 ----------

    private fun httpGet(urlStr: String): String {
        checkConfigured()
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT
        conn.readTimeout = TIMEOUT
        conn.requestMethod = "GET"
        conn.setRequestProperty("X-API-Key", API_KEY)
        try {
            return readResponse(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun httpPost(urlStr: String, body: String): String {
        checkConfigured()
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT
        conn.readTimeout = TIMEOUT
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("X-API-Key", API_KEY)
        val os: OutputStream = conn.outputStream
        os.write(body.toByteArray(Charsets.UTF_8))
        os.flush()
        os.close()
        try {
            return readResponse(conn)
        } finally {
            conn.disconnect()
        }
    }

    /** 不带钥匙的 GET（给 app_state.php 用，那个接口在网站端不计入统计） */
    fun httpGetPublic(urlStr: String): String {
        checkConfigured()
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT
        conn.readTimeout = TIMEOUT
        conn.requestMethod = "GET"
        try {
            return readResponse(conn)
        } finally {
            conn.disconnect()
        }
    }

    /** 读响应体；非 2xx 直接抛异常，错误信息带上服务端返回内容 */
    private fun readResponse(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream: InputStream? =
            if (code in 200..299) conn.inputStream else conn.errorStream
        val text = readAll(stream)
        if (code !in 200..299) throw RuntimeException("HTTP $code: $text")
        return text
    }

    private fun readAll(stream: InputStream?): String {
        if (stream == null) return ""
        val br = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
        val sb = StringBuilder()
        while (true) {
            val line = br.readLine() ?: break
            sb.append(line)
        }
        br.close()
        return sb.toString()
    }

    // ---------- 业务接口 ----------

    /** GET /api/ss_list.php */
    suspend fun list(ctx: Context): Result<List<SSItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val obj = JSONObject(httpGet(base(ctx) + "/api/ss_list.php?key=" + API_KEY))
            if (!obj.optBoolean("success", false)) {
                throw RuntimeException(obj.optString("error", "列表获取失败"))
            }
            val arr = obj.optJSONArray("data") ?: JSONArray()
            val out = ArrayList<SSItem>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    SSItem(
                        id = o.optLong("id", 0L),
                        bossType = o.optString("boss_type", ""),
                        expectedStars = o.optString("expected_stars", ""),
                        leader = o.optString("leader", ""),
                        member1 = o.optString("member1", ""),
                        member2 = o.optString("member2", ""),
                        member3 = o.optString("member3", ""),
                        member4 = o.optString("member4", ""),
                        weight = o.optInt("weight", 0),
                        expirationTime = o.optString("expiration_time", ""),
                        isVisible = o.optInt("is_visible", 1),
                        note = o.optString("note", "")
                    )
                )
            }
            out
        }
    }

    /** POST /api/ss_save.php；id=0 新增，返回新 id */
    suspend fun save(ctx: Context, item: SSItem): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
            body.put("key", API_KEY)
            body.put("id", item.id)
            body.put("boss_type", item.bossType)
            body.put("expected_stars", item.expectedStars)
            body.put("leader", item.leader)
            body.put("member1", item.member1)
            body.put("member2", item.member2)
            body.put("member3", item.member3)
            body.put("member4", item.member4)
            body.put("weight", item.weight)
            body.put("expiration_time", item.expirationTime)
            body.put("is_visible", item.isVisible)
            body.put("note", item.note)

            val obj = JSONObject(httpPost(base(ctx) + "/api/ss_save.php", body.toString()))
            if (!obj.optBoolean("success", false)) {
                throw RuntimeException(obj.optString("error", "保存失败"))
            }
            obj.optLong("id", 0L)
        }
    }

    /** POST /api/ss_delete.php */
    suspend fun delete(ctx: Context, id: Long): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject()
            body.put("key", API_KEY)
            body.put("id", id)
            val obj = JSONObject(httpPost(base(ctx) + "/api/ss_delete.php", body.toString()))
            if (!obj.optBoolean("success", false)) {
                throw RuntimeException(obj.optString("error", "删除失败"))
            }
            true
        }
    }

    /** GET /api/ss_config.json */
    suspend fun config(ctx: Context): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            JSONObject(httpGet(base(ctx) + "/api/ss_config.json"))
        }
    }
}
