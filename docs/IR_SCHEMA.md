# MacroBlocks 脚本 IR 格式规范（JSON v1）

> 本文档定义脚本文件（`.json`）的顶层结构、线程入口配置与表达式/语句格式。全部指令 `op` 枚举、参数槽类型、可选下拉项与输出值详见 [INSTRUCTIONS_REFERENCE.md](INSTRUCTIONS_REFERENCE.md)。

---

## 一、顶层结构

| 字段 | 类型 | 说明 |
| :--- | :--- | :--- |
| `schemaVersion` | Integer | IR 协议版本（当前固定 `1`） |
| `mcVersion` | String | 创建脚本时的 Minecraft 版本（如 `"1.21.10"`），用于跨版本导入警示 |
| `scriptName` | String | 脚本显示名称 |
| `variables` | Array | 脚本级共享变量数组，元素含 `name`、`type`（`NUMBER`/`BOOLEAN`/`STRING`/`VECTOR3`/`LIST`）、`initialValue` |
| `customBlocks` | Array | 本脚本内联携带的自定义指令定义（便于单文件安全分享） |
| `threads` | Array | 可执行线程数组，每个线程包含 `id`、`name`、`onStart` 入口配置及 `body` 语句数组 |
| `disabledStacks` | Array | 可选；画布上未连接 `On` 顶帽的悬空注释指令栈（含画布 `x`/`y` 坐标与 `blocks` 数组），不参与执行 |
| `disabledExprs` | Array | 可选；画布上独立放置的悬空注释表达式（含画布 `x`/`y` 坐标与 `expr`），不参与执行 |

---

## 二、线程入口（`onStart`）配置

- `triggerType`：`"HOTKEY"` | `"ON_SCRIPT_LOAD"` | `"ON_MESSAGE"` | `"ON_CONDITION"`
- `hotkey`：String（仅 `HOTKEY` 模式使用，如 `"G"`、`"LCTRL+G"`；解析器同时兼容旧版 `"key.keyboard.g"` 格式）
- `messageName`：String（仅 `ON_MESSAGE` 模式使用，与 `BROADCAST` 的 `message` 匹配）
- `condition`：ExprNode（仅 `ON_CONDITION` 模式使用，按 `false → true` 上升沿触发）
- `reentryPolicy`：`"TOGGLE"` | `"RESTART"` | `"IGNORE"`（旧脚本中的 `"PARALLEL"` 会兼容降级为 `"IGNORE"`）
- `priority`：Integer（数值越大越优先，默认 `0`；线程间抢占按键/快捷栏/视角锁时高优先级胜出）

---

## 三、核心序列化约定

- `IF` / `ELSE_IF` / `ELSE` 在编辑器画布上拆分为独立平级块，按顺序执行链路判断；解析器同时兼容旧版 `IF.else` 嵌套字段。
- `INFO_SLOT` 的区域字段 `target` 缺省为 `"PLAYER"`（可选 `"CONTAINER"`）。
- `IS_KEY_DOWN` 现使用物理按键字段 `"combo"`（如 `"W"`、`"LCTRL+M"`、`"ESC"`）；解析器仍兼容旧版逻辑键字段 `"key"`（如 `"FORWARD"`）。
- `DISPLAY` 使用 `"value"` 字段存放任意待显示表达式（支持标量、`VECTOR3` 与 `LIST`）。
- `CONCAT`（编辑器显示为 `text`）支持多段数组字段 `"parts": [ExprNode, ...]`；解析器同时兼容旧版 `"left"` / `"right"` 二元写法。
- `FOR` 循环携带 `name`（默认 `"i"`）、`from`、`to`、`step`、`autoYield` 与 `do` 循环体。
- `customBlocks` 除 `name`、`params`、`body` 外，支持可选的签名片段与画布位置字段（向后兼容旧版不含这些字段的脚本）：
  - `signature`：可选数组，元素为 `{ "kind": "TEXT", "text": "..." }` 或 `{ "kind": "PARAM", "text": "参数名" }`，用于还原紫色定义顶帽与所见即所得 `CALL_CUSTOM` 的文本/参数交错顺序。
  - `x` / `y`：可选浮点数，记录紫色定义顶帽在编辑器画布上的坐标（同时存在时启用自定义位置）。
- `INTERACT_BLOCK` 支持可选 `"action"` 字段（`"INTERACT"` / `"PLACE_MAIN"` / `"PLACE_OFF"` / `"BREAK"` / `"PUNCH"`），缺省兼容为 `"INTERACT"`。
- `BARITONE_MINE` 除保留 `"blockId"` 兼容单目标字段外，多目标时写出 `"blockIds": [ExprNode, ...]` 数组（支持字符串与 `LIST` 表达式，解析器同时兼容旧版仅含 `"blockId"` 的写法）。
- 运算表达式扩展：`ADD` / `SUB` / `MUL` / `DIV` 原生支持 `VECTOR3` 多态运算；新增 `RANDOM_RANGE`（区间随机）、`MATH_UNARY`（`prop`：15 种数学单目函数）、`VEC3_UNARY`（`prop`：5 种单向量运算）、`VEC3_BINARY`（`prop`：9 种双向量运算）。
- 新版聚合动作指令（`KEY_ACTION`、`RAW_KEY`、`MOUSE_ACTION`、`MOUSE_MOVE`、`LOOK_ACTION`、`LOOK_AT`、`CAMERA_VIEW`、`MOVE_SLOT`、`QUICK_MOVE_SLOT`、`HAND_ACTION`、`INTERACT_BLOCK`、`INTERACT_ENTITY`、`CHAT_ACTION`、`SESSION_ACTION`、`NOTIFY_ACTION`、`PLAY_SOUND`、`CLIENT_ACTION`、`BARITONE_GOTO`、`BARITONE_MINE`、`BARITONE_TASK`、`BARITONE_FOLLOW`）与全部旧版动作 IR 均可双向无损往返。

---

## 四、最小示例（新版聚合信息 + 动作指令）

```json
{
  "schemaVersion": 1,
  "mcVersion": "1.21.10",
  "scriptName": "auto_walk_and_eat",
  "variables": [
    { "name": "hunger_threshold", "type": "NUMBER", "initialValue": 14.0 }
  ],
  "customBlocks": [],
  "threads": [
    {
      "id": "thread_walk",
      "name": "切换前进",
      "onStart": {
        "triggerType": "HOTKEY",
        "hotkey": "G",
        "reentryPolicy": "TOGGLE",
        "priority": 5
      },
      "body": [
        {
          "id": "blk_1",
          "op": "KEY_ACTION",
          "key": "FORWARD",
          "mode": "DOWN"
        }
      ]
    },
    {
      "id": "thread_eat",
      "name": "自动进食",
      "onStart": {
        "triggerType": "ON_SCRIPT_LOAD",
        "reentryPolicy": "IGNORE",
        "priority": 10
      },
      "body": [
        {
          "id": "blk_10",
          "op": "WHILE",
          "condition": { "op": "CONST_BOOL", "value": true },
          "do": [
            {
              "id": "blk_11",
              "op": "WAIT_UNTIL",
              "condition": {
                "op": "LT",
                "left": { "op": "INFO_PLAYER", "prop": "HUNGER" },
                "right": { "op": "GET_VAR", "name": "hunger_threshold" }
              }
            },
            {
              "id": "blk_12",
              "op": "SELECT_SLOT",
              "slot": { "op": "INFO_ITEM", "itemId": "minecraft:cooked_beef", "prop": "HOTBAR_SLOT" }
            },
            { "id": "blk_13", "op": "KEY_HOLD", "key": "USE", "ticks": 36 }
          ]
        }
      ]
    }
  ],
  "disabledStacks": [],
  "disabledExprs": []
}
```
