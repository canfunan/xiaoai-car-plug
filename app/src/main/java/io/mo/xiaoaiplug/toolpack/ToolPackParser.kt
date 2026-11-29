package io.mo.xiaoaiplug.toolpack

import org.json.JSONArray
import org.json.JSONObject

/**
 * toolpack.json ↔ ToolPack 对象。
 *
 * 解析和校验**分开**：解析只管语法（缺字段、类型不对），校验管语义
 * （名字冲突、占位符对不上、命令为空）。这样导入流程能先告诉用户
 * 「JSON 写错了」还是「内容有风险」，不用混在一起。
 */
object ToolPackParser {

    /** 解析失败抛 [ToolPackException]，消息直接可读。 */
    fun parse(raw: String): ToolPack {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw ToolPackException("内容为空")
        val root = try {
            JSONObject(trimmed)
        } catch (t: Throwable) {
            throw ToolPackException("不是合法 JSON：${t.message}")
        }

        val ver = root.optInt("schemaVersion", 0)
        if (ver == 0) throw ToolPackException("缺少 schemaVersion")
        if (ver > ToolPack.CURRENT_SCHEMA) {
            throw ToolPackException("schemaVersion=$ver 高于本模块支持的 ${ToolPack.CURRENT_SCHEMA}，请升级模块")
        }

        val arr = root.optJSONArray("tools")
            ?: throw ToolPackException("缺少 tools 数组")
        if (arr.length() == 0) throw ToolPackException("tools 为空")
        if (arr.length() > ToolPack.MAX_TOOLS) {
            throw ToolPackException("工具数量 ${arr.length()} 超过上限 ${ToolPack.MAX_TOOLS}")
        }

        val tools = ArrayList<ToolDef>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
                ?: throw ToolPackException("tools[$i] 不是对象")
            tools.add(parseTool(o, i))
        }

        return ToolPack(
            schemaVersion = ver,
            packName = root.optString("packName", "").ifEmpty { "未命名工具包" },
            author = root.optString("author", ""),
            description = root.optString("description", ""),
            tools = tools,
        )
    }

    private fun parseTool(o: JSONObject, idx: Int): ToolDef {
        val where = "tools[$idx]"
        val name = o.optString("name", "").trim()
        if (name.isEmpty()) throw ToolPackException("$where 缺少 name")
        if (!ToolDef.NAME_PATTERN.matches(name)) {
            throw ToolPackException("$where name=「$name」不合法：要求小写字母开头，只含小写字母/数字/下划线，2-32 字符")
        }

        val desc = o.optString("description", "").trim()
        if (desc.isEmpty()) throw ToolPackException("$where ($name) 缺少 description")

        val actionObj = o.optJSONObject("action")
            ?: throw ToolPackException("$where ($name) 缺少 action")

        val paramsArr = o.optJSONArray("params") ?: JSONArray()
        val params = ArrayList<ParamDef>(paramsArr.length())
        for (j in 0 until paramsArr.length()) {
            val po = paramsArr.optJSONObject(j)
                ?: throw ToolPackException("$where.params[$j] 不是对象")
            params.add(parseParam(po, "$where.params[$j]"))
        }

        val timeout = o.optInt("timeoutSec", 10).coerceIn(
            ToolDef.MIN_TIMEOUT_SEC, ToolDef.MAX_TIMEOUT_SEC
        )

        return ToolDef(
            name = name,
            description = desc,
            modelHint = o.optString("modelHint", ""),
            mutating = o.optBoolean("mutating", false),
            timeoutSec = timeout,
            params = params,
            action = parseAction(actionObj, "$where.action"),
        )
    }

    private fun parseParam(o: JSONObject, where: String): ParamDef {
        val name = o.optString("name", "").trim()
        if (name.isEmpty()) throw ToolPackException("$where 缺少 name")
        if (!ParamDef.NAME_PATTERN.matches(name)) {
            throw ToolPackException("$where name=「$name」不合法：字母开头，只含字母/数字/下划线")
        }
        val type = o.optString("type", "string").trim().lowercase()
        if (type !in ParamDef.VALID_TYPES) {
            throw ToolPackException("$where type=「$type」不支持，只能是 ${ParamDef.VALID_TYPES.joinToString("/")}")
        }
        val enumArr = o.optJSONArray("enum")
        val enum = if (enumArr == null) emptyList() else
            (0 until enumArr.length()).mapNotNull { enumArr.optString(it, "").takeIf(String::isNotEmpty) }

        return ParamDef(
            name = name,
            type = type,
            description = o.optString("description", ""),
            required = o.optBoolean("required", false),
            enum = enum,
        )
    }

    private fun parseAction(o: JSONObject, where: String): ActionDef {
        val type = o.optString("type", "").trim().lowercase()
        return when (type) {
            ActionDef.TYPE_SHELL -> {
                val cmd = o.optString("command", "").trim()
                if (cmd.isEmpty()) throw ToolPackException("$where 缺少 command")
                if (cmd.length > ToolPack.MAX_COMMAND_LEN) {
                    throw ToolPackException("$where command 太长（${cmd.length} > ${ToolPack.MAX_COMMAND_LEN}）")
                }
                ActionDef.Shell(
                    command = cmd,
                    successText = o.optString("successText", ""),
                    failText = o.optString("failText", ""),
                    successWhen = if (o.has("successWhen")) o.optInt("successWhen", 0) else null,
                )
            }
            ActionDef.TYPE_HTTP -> {
                val url = o.optString("url", "").trim()
                if (url.isEmpty()) throw ToolPackException("$where 缺少 url")
                val hdrObj = o.optJSONObject("headers")
                val headers = LinkedHashMap<String, String>()
                hdrObj?.keys()?.forEach { k -> headers[k] = hdrObj.optString(k, "") }
                ActionDef.Http(
                    method = o.optString("method", "GET").uppercase(),
                    url = url,
                    headers = headers,
                    body = o.optString("body", ""),
                    successText = o.optString("successText", ""),
                )
            }
            else -> throw ToolPackException(
                "$where type=「$type」不支持，只能是 ${ActionDef.TYPE_SHELL}/${ActionDef.TYPE_HTTP}"
            )
        }
    }

    fun toJson(pack: ToolPack): String = pack.toJson().toString(2)
}

class ToolPackException(message: String) : Exception(message)
