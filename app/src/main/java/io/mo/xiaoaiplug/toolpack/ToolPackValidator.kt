package io.mo.xiaoaiplug.toolpack

/**
 * 语义校验 —— 语法之外的所有「这样写会出事」的检查。
 *
 * 和 [ToolPackParser] 分工：解析器负责「JSON 能不能读成对象」，
 * 这里负责「读出来了，但内容有没有坑」。
 */
object ToolPackValidator {

    /** 模板占位符：{{name}} 或 {{name|raw}} */
    private val PLACEHOLDER = Regex("\\{\\{\\s*([a-zA-Z][a-zA-Z0-9_]*)\\s*(?:\\|\\s*(raw)\\s*)?}}")

    /** 危险命令片段 —— 出现在工具里一律警告（不直接拒绝，可能是误判）。 */
    private val DANGEROUS = listOf(
        "rm -rf /" to "递归删除根目录",
        "mkfs" to "格式化分区",
        "dd if=" to "裸写磁盘",
        "> /dev/block" to "直接写块设备",
        "pm uninstall" to "卸载应用",
        "pm clear" to "清空应用数据",
        "settings put global" to "改全局设置",
    )

    /**
     * @param builtinNames 内置工具名集合，用来检测重名
     * @param existingNames 已存在的自定义工具名（更新自己时要排除掉）
     */
    fun validate(
        pack: ToolPack,
        builtinNames: Set<String>,
        existingNames: Set<String> = emptySet(),
    ): ValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        for (t in pack.tools) {
            // ---- 重名 ----
            if (t.name in builtinNames) {
                errors.add("「${t.name}」和内置工具重名")
            }
            if (!seen.add(t.name)) {
                errors.add("「${t.name}」在本包内重复")
            } else if (t.name in existingNames) {
                warnings.add("「${t.name}」已存在，导入会覆盖")
            }

            // ---- 参数重名 ----
            val pnames = mutableSetOf<String>()
            for (p in t.params) {
                if (!pnames.add(p.name)) errors.add("「${t.name}」参数「${p.name}」重复")
            }

            // ---- 占位符 vs 参数 ----
            val texts = when (val a = t.action) {
                is ActionDef.Shell -> listOf(a.command, a.successText, a.failText)
                is ActionDef.Http -> listOf(a.url, a.body, a.successText)
            }
            val used = mutableSetOf<String>()
            for (txt in texts) {
                for (m in PLACEHOLDER.findAll(txt)) {
                    val pname = m.groupValues[1]
                    used.add(pname)
                    if (pname !in pnames) {
                        errors.add("「${t.name}」模板里用了未声明的参数 {{$pname}}")
                    }
                    if (m.groupValues[2] == "raw") {
                        warnings.add("「${t.name}」的 {{$pname|raw}} 不做转义，存在命令注入风险")
                    }
                }
            }
            val unused = pnames - used
            if (unused.isNotEmpty()) {
                warnings.add("「${t.name}」声明的参数 ${unused.joinToString { "{{$it}}" }} 没被用到")
            }

            // ---- 动作类检查 ----
            if (t.action is ActionDef.Shell) {
                val cmd = t.action.command
                for ((frag, why) in DANGEROUS) {
                    if (cmd.contains(frag, ignoreCase = true)) {
                        warnings.add("「${t.name}」命令里含 `$frag`（$why），请确认确实需要")
                    }
                }
                // 发 Intent / am start 这类会改设备状态，漏标 mutating 会被写保护闸放过去
                val looksMutating = listOf("am start", "am broadcast", "input ", "svc ", "settings put")
                    .any { cmd.contains(it, ignoreCase = true) }
                if (looksMutating && !t.mutating) {
                    warnings.add("「${t.name}」看起来会改变设备状态，建议 mutating=true")
                }
            }

            if (t.action is ActionDef.Http) {
                val u = t.action.url.lowercase()
                if (u.startsWith("http://")) {
                    warnings.add("「${t.name}」用明文 HTTP，建议改 HTTPS")
                }
            }

            // ---- 描述质量 ----
            if (t.description.length < 4) {
                warnings.add("「${t.name}」description 太短，模型可能不会正确选用")
            }
        }

        return ValidationResult(errors, warnings)
    }

    /** 从任意文本里抽出用到的占位符名（干跑测试时用）。 */
    fun placeholders(text: String): List<String> =
        PLACEHOLDER.findAll(text).map { it.groupValues[1] }.toList()

    /** 检查渲染后是否还有残留的 `{{`（说明有写错的占位符）。 */
    fun hasLeftover(text: String): Boolean = text.contains("{{")
}
