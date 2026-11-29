package io.mo.xiaoaiplug.toolpack

import org.json.JSONObject

/**
 * 模板渲染 —— 把 `{{param}}` 换成真实值。
 *
 * ## 安全模型
 *
 * 默认**强制 shell 转义**。`{{dest}}` 传进来 `天安门;rm -rf /` 会被包成
 * `'天安门;rm -rf /'`，整串当作一个参数，不会被执行。
 *
 * 要插原始值必须显式写 `{{dest|raw}}` —— 导入时会给警告，让用户知道
 * 这个工具接受了不转义的输入。
 */
object TemplateRenderer {

    private val PLACEHOLDER = Regex("\\{\\{\\s*([a-zA-Z][a-zA-Z0-9_]*)\\s*(?:\\|\\s*(raw)\\s*)?}}")

    /** 单引号包裹，内部单引号按 POSIX 规则断开再拼接。 */
    fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    /** 参数注入方式：shell 场景要引号，URL 场景要百分号编码。 */
    /**
     * SHELL: 单引号包裹（命令参数用）
     * URL:   百分号编码（URL 参数用）
     * PLAIN: 原样替换（给用户看的话术用，不该带引号）
     */
    enum class Mode { SHELL, URL, PLAIN }

    /**
     * 渲染模板。
     *
     * @param missingAs 参数缺失时用什么代替；默认空串。
     *                  设成 null 表示缺失即报错（干跑测试用，能提前发现漏参数）。
     * @param mode SHELL 用单引号包裹；URL 用百分号编码。
     */
    fun render(
        template: String,
        args: JSONObject,
        missingAs: String? = "",
        mode: Mode = Mode.SHELL,
    ): RenderResult {
        val missing = mutableListOf<String>()
        val out = PLACEHOLDER.replace(template) { m ->
            val name = m.groupValues[1]
            val raw = m.groupValues[2] == "raw"
            if (!args.has(name) || args.isNull(name)) {
                missing.add(name)
                if (missingAs == null) return@replace m.value  // 原样留着，让调用方看到
                missingAs
            } else {
                // 不能用 optString —— integer/boolean 参数会被转成 "0"/"false" 这种
                // 与用户输入不符的值。按 JSON 实际类型取。
                val v = when (val o = args.opt(name)) {
                    is Number -> if (o.toDouble() == o.toLong().toDouble()) o.toLong().toString() else o.toString()
                    is Boolean -> if (o) "true" else "false"
                    null -> ""
                    else -> o.toString()
                }
                if (raw) v else when (mode) {
                    Mode.SHELL -> shellQuote(v)
                    Mode.URL -> java.net.URLEncoder.encode(v, "UTF-8")
                    Mode.PLAIN -> v
                }
            }
        }
        return RenderResult(out, missing, ToolPackValidator.hasLeftover(out))
    }

    data class RenderResult(
        val text: String,
        val missing: List<String>,
        val leftover: Boolean,
    ) {
        val ok: Boolean get() = missing.isEmpty() && !leftover
    }
}
