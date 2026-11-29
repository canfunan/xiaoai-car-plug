package io.mo.xiaoaiplug.toolpack

import android.content.Context
import android.net.Uri
import android.util.Log

/**
 * 自定义工具包的持久化。
 *
 * ## 为什么必须走 ContentProvider 而不是直接 SharedPreferences
 *
 * 工具**在小爱进程里执行**（模块 hook 注入 com.miui.voiceassist），
 * 配置界面在模块自己的进程。两边都要读同一份数据。
 *
 * - `MODE_MULTI_PROCESS`：Android 9+ 已实际失效，两个进程各持一份内存缓存，
 *   A 改了 B 看不到。
 * - 直接开文件：模块 data 目录在只跑 hook 时可能还没建。
 *
 * 项目已有现成通道：`ConfigProvider.call("get"/"set")`。它跑在模块进程，
 * 拿的是模块自己的 SharedPreferences，天然一致。
 *
 * 本类**优先走 Provider**；Provider 不可达时（比如在模块进程内直接调用，
 * 或 provider 尚未初始化）回落到本地 prefs —— 模块进程和 provider 同进程，
 * 本地读写就是同一份数据，不会有分歧。
 */
object ToolPackStore {

    private const val TAG = "ToolPack"
    private const val PREFS = "xiaoai_toolpack"
    /** 必须和 ConfigKeys.TOOLPACK_JSON 一致 —— 跨进程走 provider 时按这个 key 取。 */
    private const val KEY_JSON = "toolpack_json"

    /** provider 的 authority，和 ConfigProvider 保持一致。 */
    private const val AUTHORITY = "io.mo.xiaoaiplug.config"
    private const val METHOD_GET = "get"
    private const val METHOD_SET = "set"

    /** 读原始 JSON 串；没有则返回 null。 */
    fun raw(context: Context): String? {
        // 先试 Provider（跨进程场景）
        providerGet(context, KEY_JSON)?.let { if (it.isNotBlank()) return it }
        // 回落本地（同进程场景）
        return runCatching {
            prefs(context).getString(KEY_JSON, null)?.takeIf { it.isNotBlank() }
        }.getOrElse {
            Log.w(TAG, "读 toolpack 失败: ${it.message}")
            null
        }
    }

    fun load(context: Context): ToolPack? {
        val raw = raw(context) ?: return null
        return runCatching { ToolPackParser.parse(raw) }.getOrElse {
            Log.w(TAG, "toolpack 解析失败: ${it.message}")
            null
        }
    }

    fun save(context: Context, pack: ToolPack): Boolean =
        saveRaw(context, ToolPackParser.toJson(pack))

    fun saveRaw(context: Context, json: String): Boolean {
        // 两边都写：Provider 那边供小爱进程读，本地这份供模块进程直接读
        val okProvider = providerSet(context, KEY_JSON, json)
        val okLocal = runCatching {
            prefs(context).edit().putString(KEY_JSON, json).commit()
        }.getOrElse {
            Log.w(TAG, "保存 toolpack 失败: ${it.message}")
            false
        }
        return okProvider || okLocal
    }

    fun clear(context: Context): Boolean {
        providerSet(context, KEY_JSON, "")
        return runCatching {
            prefs(context).edit().remove(KEY_JSON).commit()
        }.getOrElse { false }
    }

    /** 从包里删掉一个工具，返回新包（工具不存在则原样返回）。 */
    fun removeTool(context: Context, name: String): ToolPack? {
        val pack = load(context) ?: return null
        val kept = pack.tools.filterNot { it.name == name }
        if (kept.size == pack.tools.size) return pack
        val next = pack.copy(tools = kept)
        save(context, next)
        return next
    }

    /** 新增或覆盖一个工具。 */
    fun upsertTool(context: Context, tool: ToolDef): ToolPack {
        val pack = load(context) ?: ToolPack(packName = "自定义工具")
        val list = pack.tools.toMutableList()
        val idx = list.indexOfFirst { it.name == tool.name }
        if (idx >= 0) list[idx] = tool else list.add(tool)
        val next = pack.copy(tools = list)
        save(context, next)
        return next
    }

    // ---------------- Provider 桥 ----------------

    private fun providerGet(context: Context, key: String): String? = runCatching {
        val uri = Uri.parse("content://$AUTHORITY")
        val b = context.contentResolver.call(uri, METHOD_GET, null, null) ?: return null
        b.getString(key)
    }.getOrElse {
        // provider 不可达是正常情况（模块进程内没有跨进程必要），不刷日志
        null
    }

    private fun providerSet(context: Context, key: String, value: String): Boolean = runCatching {
        val uri = Uri.parse("content://$AUTHORITY")
        val extras = android.os.Bundle().apply { putString(key, value) }
        context.contentResolver.call(uri, METHOD_SET, null, extras) != null
    }.getOrElse { false }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
