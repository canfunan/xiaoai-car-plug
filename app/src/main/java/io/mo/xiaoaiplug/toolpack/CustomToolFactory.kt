package io.mo.xiaoaiplug.toolpack

import android.content.Context
import android.util.Log
import io.mo.xiaoaiplug.config.Tools
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 把自定义 [ToolDef] 转成可执行的 [Tools.Spec]。
 *
 * 转换后的 Spec 和内置工具**完全等价** —— 同样走 `mutating` 写保护闸、
 * 同样受 shell 策略约束、同样出现在工具表里给模型选。
 */
object CustomToolFactory {

    private const val TAG = "CustomTool"

    /** 自定义工具名统一加前缀，避免和内置/MCP 撞名，也让模型能区分来源。 */
    const val PREFIX = "custom_"

    fun toSpec(def: ToolDef): Tools.Spec = Tools.Spec(
        name = PREFIX + def.name,
        description = def.description,
        modelHint = buildString {
            append("[自定义工具] ")
            if (def.modelHint.isNotEmpty()) append(def.modelHint)
        },
        params = def.params.map {
            Tools.Param(
                name = it.name,
                type = it.type,
                description = it.description,
                required = it.required,
                enum = it.enum.takeIf { e -> e.isNotEmpty() },
            )
        },
        // 关键：继承写保护。声明了 mutating 的自定义工具，在「本轮没被模块接管」时
        // 一样会被 Tools.execute 拦下，不会变成绕过闸门的后门。
        mutating = def.mutating,
        handler = { args, ctx -> execute(def, args, ctx) },
    )

    /** 把整包转成 Spec 列表。解析失败的工具跳过，不影响其他工具。 */
    fun toSpecs(pack: ToolPack): List<Tools.Spec> = pack.tools.mapNotNull { def ->
        runCatching { toSpec(def) }.getOrElse {
            Log.w(TAG, "工具 ${def.name} 转换失败: ${it.message}")
            null
        }
    }

    private fun execute(def: ToolDef, args: JSONObject, ctx: Context?): String {
        return when (val action = def.action) {
            is ActionDef.Shell -> runShell(def, action, args)
            is ActionDef.Http -> runHttp(def, action, args, ctx)
        }
    }

    private fun runShell(def: ToolDef, action: ActionDef.Shell, args: JSONObject): String {
        val rendered = TemplateRenderer.render(action.command, args)
        if (!rendered.ok) {
            return buildString {
                append("error: 模板渲染失败")
                if (rendered.missing.isNotEmpty()) {
                    append("，缺少参数 ").append(rendered.missing.joinToString { "{{$it}}" })
                }
                if (rendered.leftover) append("，存在无法解析的占位符")
            }
        }

        val cmd = rendered.text
        Log.i(TAG, "执行 ${def.name}: $cmd")

        // 走 Tools 的 sh() 不现实（它是 private），这里自己起进程。
        // 优先 root，失败回落普通 shell —— 和内置工具的降级策略一致。
        val result = runCatching { exec(arrayOf("su", "-c", cmd), def.timeoutSec) }
            .getOrElse {
                runCatching { exec(arrayOf("sh", "-c", cmd), def.timeoutSec) }
                    .getOrElse { e2 -> return "error: ${e2.message}" }
            }

        // 有 successText 就不解析输出，直接回话术（适合「发个 Intent 就完事」）
        if (action.successText.isNotEmpty()) {
            val want = action.successWhen
            val ok = if (want == null) result.exit == 0 else result.exit == want
            return if (ok) {
                TemplateRenderer.render(action.successText, args, mode = TemplateRenderer.Mode.PLAIN).text
            } else {
                val fail = action.failText.ifEmpty { "执行失败（退出码 ${result.exit}）" }
                TemplateRenderer.render(fail, args, mode = TemplateRenderer.Mode.PLAIN).text
            }
        }

        // 没有话术就把输出原样给模型
        return buildString {
            if (result.exit != 0) append("(退出码 ${result.exit})\n")
            append(result.output.ifEmpty { "(无输出)" })
        }
    }

    private fun runHttp(
        def: ToolDef, action: ActionDef.Http, args: JSONObject, ctx: Context?
    ): String {
        val urlR = TemplateRenderer.render(action.url, args, missingAs = null, mode = TemplateRenderer.Mode.URL)
        if (urlR.missing.isNotEmpty()) {
            return "error: URL 缺少参数 ${urlR.missing.joinToString { "{{$it}}" }}"
        }
        // URL 模式已经做过百分号编码，直接用
        val url = urlR.text

        return runCatching {
            val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            conn.requestMethod = action.method
            conn.connectTimeout = def.timeoutSec * 1000
            conn.readTimeout = def.timeoutSec * 1000
            action.headers.forEach { (k, v) ->
                conn.setRequestProperty(k, TemplateRenderer.render(v, args, mode = TemplateRenderer.Mode.URL).text)
            }
            if (action.body.isNotEmpty() && action.method != "GET") {
                conn.doOutput = true
                conn.outputStream.use { os ->
                    os.write(TemplateRenderer.render(action.body, args, mode = TemplateRenderer.Mode.URL).text.toByteArray())
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (action.successText.isNotEmpty() && code in 200..299) {
                TemplateRenderer.render(action.successText, args, mode = TemplateRenderer.Mode.PLAIN).text
            } else {
                "HTTP $code\n${text.take(4000)}"
            }
        }.getOrElse { "error: ${it.message}" }
    }

    private data class ExecResult(val exit: Int, val output: String)

    private fun exec(argv: Array<String>, timeoutSec: Int): ExecResult {
        val proc = ProcessBuilder(*argv)
            .redirectErrorStream(true)
            .start()
        val out = StringBuilder()
        val reader = Thread {
            runCatching {
                proc.inputStream.bufferedReader().use { br ->
                    var line = br.readLine()
                    while (line != null) {
                        if (out.length < 8000) out.append(line).append('\n')
                        line = br.readLine()
                    }
                }
            }
        }
        reader.isDaemon = true
        reader.start()
        val finished = proc.waitFor(timeoutSec.toLong(), TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return ExecResult(-1, out.toString().ifEmpty { "命令超时（${timeoutSec}s）" })
        }
        reader.join(500)
        return ExecResult(proc.exitValue(), out.toString().trim())
    }
}
