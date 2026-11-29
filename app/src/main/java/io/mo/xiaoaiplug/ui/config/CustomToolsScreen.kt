package io.mo.xiaoaiplug.ui.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.mo.xiaoaiplug.toolpack.ToolPackParser
import io.mo.xiaoaiplug.toolpack.ToolPackStore
import io.mo.xiaoaiplug.toolpack.ToolPackValidator
import io.mo.xiaoaiplug.config.Tools
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 自定义工具管理页。
 *
 * 不做图形化编辑器 —— 工具定义本身就是 JSON，直接编辑比一层层面板更快，
 * 也不会因为面板改动而和解析器行为不一致。这里只负责：看、导入、导出、删。
 */
@Composable
fun CustomToolsScreen(
    bottomInset: Dp,
    onBack: () -> Unit,
    context: android.content.Context,
) {
    var refresh by remember { mutableStateOf(0) }
    var editorOpen by remember { mutableStateOf(false) }
    var editorText by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    val pack = remember(refresh) { ToolPackStore.load(context) }

    SubScreen(title = "自定义工具", bottomInset = bottomInset, onBack = onBack) {
        // ---------- 状态条 ----------
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val count = pack?.tools?.size ?: 0
                    Text(
                        if (count == 0) "还没有自定义工具" else "共 $count 个工具",
                        style = MiuixTheme.textStyles.body1
                    )
                    Text(
                        "工具存在 SharedPreferences，跨进程共享；改完立即生效，不用重启",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    if (message.isNotEmpty()) {
                        Text(message, style = MiuixTheme.textStyles.footnote1)
                    }
                }
            }
        }

        // ---------- 工具列表 ----------
        if (pack != null && pack.tools.isNotEmpty()) {
            item { SmallTitle("工具列表") }
            for (t in pack.tools) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "custom_${t.name}",
                                    style = MiuixTheme.textStyles.body1
                                )
                                if (t.mutating) {
                                    Text(
                                        "写",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                t.description,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            if (t.params.isNotEmpty()) {
                                Text(
                                    t.params.joinToString(", ") {
                                        it.name + ":" + it.type + (if (it.required) "*" else "")
                                    },
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    text = "删除",
                                    onClick = {
                                        ToolPackStore.removeTool(context, t.name)
                                        message = "已删除 ${t.name}"
                                        refresh++
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---------- 导入 ----------
        item { SmallTitle("导入") }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "粘贴 toolpack JSON 后点导入。格式见 TOOLPACK-SPEC.md",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    TextButton(
                        text = if (editorOpen) "收起编辑器" else "打开编辑器",
                        onClick = {
                            editorOpen = !editorOpen
                            if (editorOpen && editorText.isEmpty()) {
                                editorText = pack?.let { ToolPackParser.toJson(it) } ?: ""
                            }
                        }
                    )
                    if (editorOpen) {
                        TextField(
                            value = editorText,
                            onValueChange = { editorText = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = "toolpack JSON"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                text = "校验",
                                onClick = {
                                    message = runCatching {
                                        val p = ToolPackParser.parse(editorText)
                                        val builtin = Tools.ALL.map { it.name }.toSet()
                                        val existing = ToolPackStore.load(context)
                                            ?.tools?.map { it.name }?.toSet() ?: emptySet()
                                        ToolPackValidator.validate(p, builtin, existing).render()
                                    }.getOrElse { "❌ ${it.message}" }
                                }
                            )
                            TextButton(
                                text = "导入",
                                onClick = {
                                    message = runCatching {
                                        val p = ToolPackParser.parse(editorText)
                                        val builtin = Tools.ALL.map { it.name }.toSet()
                                        val existing = ToolPackStore.load(context)
                                            ?.tools?.map { it.name }?.toSet() ?: emptySet()
                                        val v = ToolPackValidator.validate(p, builtin, existing)
                                        if (!v.ok) {
                                            v.render()
                                        } else {
                                            val cur = ToolPackStore.load(context)
                                                ?: p.copy(tools = emptyList())
                                            val merged = cur.tools.toMutableList()
                                            for (t in p.tools) {
                                                val i = merged.indexOfFirst { it.name == t.name }
                                                if (i >= 0) merged[i] = t else merged.add(t)
                                            }
                                            if (ToolPackStore.save(context, cur.copy(tools = merged))) {
                                                refresh++
                                                "✅ 已导入 ${p.tools.size} 个工具" +
                                                        if (v.warnings.isNotEmpty()) "\n${v.render()}" else ""
                                            } else "❌ 保存失败"
                                        }
                                    }.getOrElse { "❌ ${it.message}" }
                                }
                            )
                        }
                    }
                }
            }
        }

        // ---------- 导出 ----------
        item { SmallTitle("导出") }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "把当前所有自定义工具导出成 JSON，可分享给别人或备份",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            text = "导出到剪贴板",
                            onClick = {
                                message = runCatching {
                                    val p = ToolPackStore.load(context)
                                    if (p == null || p.tools.isEmpty()) {
                                        "没有可导出的工具"
                                    } else {
                                        val json = ToolPackParser.toJson(p)
                                        val cm = context.getSystemService(
                                            android.content.Context.CLIPBOARD_SERVICE
                                        ) as android.content.ClipboardManager
                                        cm.setPrimaryClip(
                                            android.content.ClipData.newPlainText("toolpack", json)
                                        )
                                        "✅ 已复制 ${json.length} 字符到剪贴板"
                                    }
                                }.getOrElse { "❌ ${it.message}" }
                            }
                        )
                        TextButton(
                            text = "查看 JSON",
                            onClick = {
                                editorOpen = true
                                editorText = pack?.let { ToolPackParser.toJson(it) } ?: ""
                                message = "已载入编辑器"
                            }
                        )
                    }
                }
            }
        }

        // ---------- 清空 ----------
        if (pack != null && pack.tools.isNotEmpty()) {
            item { SmallTitle("危险操作") }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "清空会删掉全部自定义工具，内置工具不受影响",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        TextButton(
                            text = "清空全部",
                            onClick = {
                                ToolPackStore.clear(context)
                                message = "已清空"
                                refresh++
                            }
                        )
                    }
                }
            }
        }
    }
}
