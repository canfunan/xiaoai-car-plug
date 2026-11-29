package io.mo.xiaoaiplug.toolpack

import org.json.JSONArray
import org.json.JSONObject

/**
 * 自定义工具包 —— 让用户（或模型自己）在不重新编译 APK 的前提下加工具。
 *
 * 设计取舍：
 *
 * - **JSON 而不是 YAML**：项目已经全用 org.json，零新依赖；Android 自带解析。
 * - **shell 模板而不是写代码**：模型能直接产出，不需要编译，也不会引入任意代码执行
 *   的更大风险面（它本来就有 run_shell，但工具包至少能被静态审阅）。
 * - **参数强制转义**：`{{name}}` 默认走 shellQuote，`{{name|raw}}` 要显式声明，
 *   避免「天安门;rm -rf /」这种注入。
 */
data class ToolPack(
    val schemaVersion: Int = CURRENT_SCHEMA,
    val packName: String = "",
    val author: String = "",
    val description: String = "",
    val tools: List<ToolDef> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("packName", packName)
        if (author.isNotEmpty()) put("author", author)
        if (description.isNotEmpty()) put("description", description)
        put("tools", JSONArray().also { arr -> tools.forEach { arr.put(it.toJson()) } })
    }

    companion object {
        const val CURRENT_SCHEMA = 1
        const val MAX_TOOLS = 100
        const val MAX_COMMAND_LEN = 4000
    }
}

/** 单个工具定义。 */
data class ToolDef(
    val name: String,
    val description: String,
    val modelHint: String = "",
    val mutating: Boolean = false,
    val timeoutSec: Int = 10,
    val params: List<ParamDef> = emptyList(),
    val action: ActionDef,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("description", description)
        if (modelHint.isNotEmpty()) put("modelHint", modelHint)
        put("mutating", mutating)
        put("timeoutSec", timeoutSec)
        put("params", JSONArray().also { arr -> params.forEach { arr.put(it.toJson()) } })
        put("action", action.toJson())
    }

    companion object {
        /** 小写字母开头，允许小写字母/数字/下划线，2-32 字符。 */
        val NAME_PATTERN = Regex("^[a-z][a-z0-9_]{1,31}$")
        const val MAX_TIMEOUT_SEC = 60
        const val MIN_TIMEOUT_SEC = 1
    }
}

/** 参数定义，最终会转成 JSON Schema 给模型。 */
data class ParamDef(
    val name: String,
    /** string / integer / boolean */
    val type: String = "string",
    val description: String = "",
    val required: Boolean = false,
    val enum: List<String> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("type", type)
        if (description.isNotEmpty()) put("description", description)
        put("required", required)
        if (enum.isNotEmpty()) put("enum", JSONArray(enum))
    }

    companion object {
        val VALID_TYPES = setOf("string", "integer", "boolean")
        val NAME_PATTERN = Regex("^[a-z][a-zA-Z0-9_]{0,31}$")
    }
}

/** 动作定义：工具被调用时到底做什么。 */
sealed class ActionDef {
    abstract fun toJson(): JSONObject

    /**
     * 执行 shell 命令。
     *
     * @param successText 有则直接返回这句话（不解析 stdout），
     *                    适合「发个 Intent 就完事」的工具。
     * @param successWhen 退出码判定，null 表示只看命令是否抛异常。
     */
    data class Shell(
        val command: String,
        val successText: String = "",
        val failText: String = "",
        val successWhen: Int? = null,
    ) : ActionDef() {
        override fun toJson(): JSONObject = JSONObject().apply {
            put("type", "shell")
            put("command", command)
            if (successText.isNotEmpty()) put("successText", successText)
            if (failText.isNotEmpty()) put("failText", failText)
            successWhen?.let { put("successWhen", it) }
        }
    }

    /** 发 HTTP 请求。 */
    data class Http(
        val method: String = "GET",
        val url: String,
        val headers: Map<String, String> = emptyMap(),
        val body: String = "",
        val successText: String = "",
    ) : ActionDef() {
        override fun toJson(): JSONObject = JSONObject().apply {
            put("type", "http")
            put("method", method)
            put("url", url)
            if (headers.isNotEmpty()) {
                // 不用 JSONObject(Map) —— 它吃裸类型，Kotlin 下会报 unchecked cast
                val h = JSONObject()
                headers.forEach { (k, v) -> h.put(k, v) }
                put("headers", h)
            }
            if (body.isNotEmpty()) put("body", body)
            if (successText.isNotEmpty()) put("successText", successText)
        }
    }

    companion object {
        const val TYPE_SHELL = "shell"
        const val TYPE_HTTP = "http"
    }
}

/** 校验结果：要么通过，要么带一组可读的错误。 */
data class ValidationResult(
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
) {
    val ok: Boolean get() = errors.isEmpty()

    fun render(): String = buildString {
        if (errors.isNotEmpty()) {
            append("❌ 校验失败 (").append(errors.size).append(" 处):\n")
            errors.forEach { append("  · ").append(it).append('\n') }
        }
        if (warnings.isNotEmpty()) {
            append("⚠️ 警告 (").append(warnings.size).append(" 处):\n")
            warnings.forEach { append("  · ").append(it).append('\n') }
        }
        if (ok && warnings.isEmpty()) append("✅ 校验通过")
    }
}
