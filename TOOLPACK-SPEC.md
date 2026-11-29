# 自定义工具包规范 (ToolPack Spec v1)

给 AI 和用户看的工具定义规范。按这个写，工具就能直接跑，不用改代码、不用重新编译。

---

## 1. 最小示例

```json
{
  "schemaVersion": 1,
  "packName": "我的工具",
  "tools": [
    {
      "name": "vibrate",
      "description": "让手机震动一下",
      "params": [],
      "action": {
        "type": "shell",
        "command": "cmd vibrator vibrate 200",
        "successText": "已震动"
      }
    }
  ]
}
```

导入后工具名是 `custom_vibrate`（自动加前缀，避免和内置撞名）。

---

## 2. 顶层字段

| 字段 | 必填 | 类型 | 说明 |
|---|---|---|---|
| `schemaVersion` | ✅ | int | 固定 `1` |
| `packName` | | string | 包名，留空则「未命名工具包」 |
| `author` | | string | 作者 |
| `description` | | string | 包说明 |
| `tools` | ✅ | array | 工具列表，1~100 个 |

---

## 3. 工具字段

| 字段 | 必填 | 类型 | 说明 |
|---|---|---|---|
| `name` | ✅ | string | 小写字母开头，只含 `a-z0-9_`，2~32 字符 |
| `description` | ✅ | string | 一句话说明，模型靠它决定要不要用 |
| `modelHint` | | string | 给模型的补充提示（不进界面） |
| `mutating` | | bool | 会改变设备状态就设 `true`，默认 `false` |
| `timeoutSec` | | int | 超时秒数，1~60，默认 10 |
| `params` | | array | 参数定义 |
| `action` | ✅ | object | 具体做什么 |

### `mutating` 很重要

设 `true` 的工具，在「本轮对话没被模块接管」时会被**拦下不执行**。这是防止模型在闲聊轮里乱动设备的保护闸。

发 Intent、改设置、按键、写文件 —— 这些都该设 `true`。

---

## 4. 参数定义

```json
{
  "name": "city",
  "type": "string",
  "description": "城市名，如 北京",
  "required": true,
  "enum": ["北京", "上海", "广州"]
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `name` | ✅ | 字母开头，只含字母数字下划线 |
| `type` | | `string` / `integer` / `boolean`，默认 `string` |
| `description` | | 参数说明 |
| `required` | | 是否必填，默认 `false` |
| `enum` | | 限定可选值 |

---

## 5. 动作类型

### 5.1 shell —— 执行命令

```json
{
  "type": "shell",
  "command": "am start -a android.intent.action.VIEW -d 'androidauto://navi?poiname={{dest}}&lat={{lat}}&lon={{lon}}' -p com.autonavi.amapauto",
  "successText": "正在导航到 {{dest}}",
  "failText": "导航失败",
  "successWhen": 0
}
```

| 字段 | 说明 |
|---|---|
| `command` | ✅ 要执行的命令，最长 4000 字符 |
| `successText` | 有则**直接返回这句话**，不解析输出 |
| `failText` | 失败时返回的话术 |
| `successWhen` | 退出码等于该值算成功；不填则只看命令是否抛异常 |

**命令通过 root 执行**（`su -c`），失败回落普通 shell。

### 5.2 http —— 请求接口

```json
{
  "type": "http",
  "method": "GET",
  "url": "https://wttr.in/{{city}}?format=3",
  "headers": { "User-Agent": "curl" },
  "successText": "查询成功"
}
```

| 字段 | 说明 |
|---|---|
| `method` | `GET` / `POST` / ... |
| `url` | ✅ 必填 |
| `headers` | 请求头 |
| `body` | 请求体（GET 时忽略） |
| `successText` | 2xx 时返回的话术 |

---

## 6. 模板占位符

在 `command` / `url` / `body` / `successText` / `failText` 里可以用参数：

| 写法 | 行为 |
|---|---|
| `{{name}}` | 参数值，**自动转义** |
| `{{name\|raw}}` | 参数值，**不转义** |

### 转义规则（关键安全设计）

- **shell 场景**：`{{name}}` → `'值'`（单引号包裹，内部单引号按 POSIX 规则断开）
  - 传 `天安门;rm -rf /` → `'天安门;rm -rf /'`，整串当一个参数，不会被执行
- **http 场景**：`{{name}}` → 百分号编码
  - 传 `北京` → `%E5%8C%97%E4%BA%AC`

**除非你明确知道自己在干什么，否则永远别用 `|raw`。** 用了会在导入时收到警告。

---

## 7. 完整示例：导航工具

```json
{
  "schemaVersion": 1,
  "packName": "车机工具",
  "tools": [
    {
      "name": "navi",
      "description": "导航到指定地点",
      "modelHint": "用户说导航到X时用。必须同时给坐标，否则高德只开主界面不算路。",
      "mutating": true,
      "timeoutSec": 10,
      "params": [
        { "name": "name", "type": "string", "description": "地点名", "required": true },
        { "name": "lat", "type": "string", "description": "纬度", "required": true },
        { "name": "lon", "type": "string", "description": "经度", "required": true }
      ],
      "action": {
        "type": "shell",
        "command": "am start -a android.intent.action.VIEW -d 'androidauto://navi?poiname={{name}}&lat={{lat}}&lon={{lon}}' -p com.autonavi.amapauto",
        "successText": "正在导航到 {{name}}"
      }
    }
  ]
}
```

---

## 8. 校验规则

导入时会检查这些，**任何一条 errors 都会拒绝导入**：

### 错误（拒绝）

1. JSON 语法不合法
2. `schemaVersion` 缺失或高于支持版本
3. `tools` 缺失或为空
4. 工具数超过 100
5. `name` 格式不合法
6. `name` 和内置工具重名
7. `name` 在本包内重复
8. `description` 为空
9. `action.type` 不是 `shell` / `http`
10. `action.command` 或 `action.url` 为空
11. `command` 超过 4000 字符
12. 模板用了未声明的参数（如 `{{foo}}` 但 params 里没 `foo`）
13. 参数名重复
14. 参数 `type` 不是 `string`/`integer`/`boolean`

### 警告（可导入，但会提示）

1. 工具名已存在，导入会覆盖
2. 用了 `{{x|raw}}` 不做转义
3. 命令含危险片段（`rm -rf /`、`mkfs`、`dd if=` 等）
4. 命令看起来会改设备状态（`am start`/`input`/`settings put`）但没设 `mutating`
5. HTTP 用明文 `http://`
6. 声明的参数没被用到
7. `description` 太短

---

## 9. 测试流程

**写完必须先用 `tool_test` 干跑**，确认渲染结果再实际调用。

```
tool_test(name="navi", args={"name":"天安门","lat":"39.9087","lon":"116.3975"})
```

返回：

```
工具: custom_navi
类型: shell
mutating: true
超时: 10s

最终命令:
am start -a android.intent.action.VIEW -d 'androidauto://navi?poiname='\''天安门'\''&lat='\''39.9087'\''&lon='\''116.3975'\''' -p com.autonavi.amapauto

✅ 渲染正常，可以实际调用
```

检查点：
- 参数都替换成了真实值
- 没有 `{{` 残留
- 引号包裹正确（`'天安门'` 而不是裸的 `天安门`）
- 命令整体符合预期

---

## 10. AI 自扩展工作流

模型可以完全自主地加工具：

```
1. app_components(package="com.xxx")
   → 看有哪些组件

2. app_intent_filters(package="com.xxx", filter="navi")
   → 看支持什么 scheme/host

3. intent_resolve(uri="xxx://yyy?zzz=1")
   → 验证这个 URI 真能被响应

4. tool_add(json="...")
   → 写入工具

5. tool_test(name="...", args={...})
   → 干跑验证渲染

6. 实际调用 custom_xxx
```

---

## 11. 常见坑

### 坑 1：URI 参数没转义

❌ `-d 'xxx://navi?name={{name}}'`
- `{{name}}` 会被包成 `'值'`，嵌在已有单引号里就破了

✅ `-d 'xxx://navi?name={{name}}'` 里其实没问题 —— 因为整个 URI 已被外层单引号包住，`{{name}}` 展开成 `'值'` 会变成 `'xxx://navi?name='值''`，**这是错的**。

**正确做法**：URI 里的参数用 `|raw` + 自己保证安全，或者把 URI 拆开：

```json
"command": "am start -a android.intent.action.VIEW -d \"androidauto://navi?poiname={{name|raw}}&lat={{lat}}\" -p com.autonavi.amapauto"
```

### 坑 2：忘了设 mutating

发 Intent 不设 `mutating: true`，在闲聊轮里可能被放过去执行。

### 坑 3：successText 里用了参数但没声明

`successText: "正在播放 {{song}}"` 但 params 里没 `song` → 校验失败。

### 坑 4：以为 stdout 会被解析

有 `successText` 时**不会**解析命令输出，直接返回话术。要看输出就别写 `successText`。
