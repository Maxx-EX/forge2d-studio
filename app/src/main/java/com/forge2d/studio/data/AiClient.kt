package com.forge2d.studio.data

import android.content.Context
import com.forge2d.studio.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Minimal OpenAI-compatible chat client. No SDK, no reflection — just an
 * HTTP POST and org.json, so the APK stays small and offline-first.
 *
 * Endpoint / key / model are editable in-app (AI 设置) and default to the
 * values baked in at build time from FORGE2D_AI_* environment variables.
 */
object AiClient {

    private const val PREFS = "forge2d_ai"

    data class Settings(val base: String, val key: String, val model: String)

    fun settings(ctx: Context): Settings {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Settings(
            base = p.getString("base", null) ?: BuildConfig.AI_BASE,
            key = p.getString("key", null) ?: BuildConfig.AI_KEY,
            model = p.getString("model", null) ?: BuildConfig.AI_MODEL
        )
    }

    fun save(ctx: Context, s: Settings) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("base", s.base)
            .putString("key", s.key)
            .putString("model", s.model)
            .apply()
    }

    fun isConfigured(ctx: Context): Boolean = settings(ctx).key.isNotBlank()

    const val SYSTEM_PROMPT = """你是 Forge2D 引擎的 ForgeScript 助手。ForgeScript 语法如下：
- 事件块：on start { } / on update(dt) { } / on collide(other) { } / on touch(tx, ty) { }
- 语句：var x = 1  let y = 2  赋值  if/else  while  return  break  continue
- 内建变量（可读写）：x y vx vy grounded ix iy rot self dt time cam_x cam_y
- 动作：move(dx,dy) setpos(x,y) push(vx,vy) impulse(dx,dy) scale(s) rotate(deg)
  tint(r,g,b,a) alpha(a) visible(0/1) show() hide() text("..") emit(n)
  spawn("模板名",x,y) destroy() log("..") play("音效名") restart() goto_scene("场景名")
- 查询：getx() gety() getvx() getvy() find_x("名字") find_y("名字") tag_count("tag")
  dist_to("名字") action("jump") overlap("名字")
- 数学：rand(a,b) abs sin cos floor ceil round sqrt min max clamp sign
输出要求：只输出可直接保存的 .fgs 代码，不要 Markdown 代码围栏，不要解释。"""

    class AiException(message: String) : Exception(message)

    /**
     * Blocking chat call. Must be invoked off the main thread.
     */
    fun chat(ctx: Context, userPrompt: String, temperature: Double = 0.35, maxTokens: Int = 1400): String {
        val s = settings(ctx)
        if (s.key.isBlank()) throw AiException("还没有配置 API Key，去「AI 设置」里填一个")
        val base = s.base.trimEnd('/')
        val url = URL("$base/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = TimeUnit.SECONDS.toMillis(20).toInt()
            readTimeout = TimeUnit.SECONDS.toMillis(120).toInt()
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${s.key}")
        }

        val body = JSONObject().apply {
            put("model", s.model)
            put("temperature", temperature)
            put("max_tokens", maxTokens)
            put("stream", false)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            })
        }

        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            } ?: ""
            if (code !in 200..299) {
                throw AiException("HTTP $code: " + text.take(300))
            }
            val root = JSONObject(text)
            val choices = root.optJSONArray("choices")
                ?: throw AiException("返回里没有 choices: " + text.take(300))
            if (choices.length() == 0) throw AiException("模型没有返回内容")
            val msg = choices.getJSONObject(0).optJSONObject("message")
            val content = msg?.optString("content", "") ?: ""
            if (content.isBlank()) throw AiException("模型返回空内容")
            return stripFences(content)
        } finally {
            conn.disconnect()
        }
    }

    private fun stripFences(s: String): String {
        var t = s.trim()
        if (t.startsWith("```")) {
            val nl = t.indexOf('\n')
            if (nl > 0) t = t.substring(nl + 1)
            if (t.endsWith("```")) t = t.dropLast(3)
        }
        return t.trim()
    }

    /* ---------------- task prompts ---------------- */
    fun promptNewScript(idea: String, template: String) =
        "场景模板是 $template。请写一个 ForgeScript 脚本实现：$idea"

    fun promptExplain(code: String, error: String) =
        if (error.isBlank()) "解释下面这段 ForgeScript 在做什么，指出潜在问题：\n$code"
        else "这段 ForgeScript 编译报错：$error\n代码：\n$code\n请给出修正后的完整代码。"

    fun promptOptimize(code: String) =
        "优化这段 ForgeScript 的性能与可读性，保持行为不变：\n$code"
}

