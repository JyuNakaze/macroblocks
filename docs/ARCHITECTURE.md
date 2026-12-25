# MacroBlocks 项目架构与运行时规范

> 本文档定义 MacroBlocks 的多模块架构红线、协程虚拟机执行语义、输入仲裁优先级、信息查询与槽位异常保护约定、生命周期与安全机制，以及外部寻路扩展架构。
>
> **相关文档**：纯 UI 外观与交互设计规范见 [BLOCK_DESIGN_SPEC.md](BLOCK_DESIGN_SPEC.md)；跨版本接口清单见 [BRIDGE_API.md](BRIDGE_API.md)；JSON IR 结构见 [IR_SCHEMA.md](IR_SCHEMA.md)；全量指令参考见 [INSTRUCTIONS_REFERENCE.md](INSTRUCTIONS_REFERENCE.md)；开发历程见 [HISTORY.md](HISTORY.md)。

---

## 一、项目概览

MacroBlocks 是一个面向 Minecraft 的纯客户端可视化指令块自动化模组（设计灵感来自 Juno: New Origins 的 Vizzy）。玩家可通过游戏内自绘编辑器编写多线程自动化脚本，并由快捷键、脚本加载、线程消息或条件上升沿触发运行。

---

## 二、多模块隔离红线（硬性约束）

为保证未来多版本移植能力（`1.12.2 ~ 26.xx`），仓库严格执行三层解耦：

- **`core/`（纯 Java 8 字节码目标，major version `52`）**：
  - **严禁导入**：`net.minecraft.*`、`net.fabricmc.*`、`org.lwjgl.*`、`com.google.gson.*`。
  - **职责**：JSON 解析与序列化、Script IR 模型、20Hz 协程调度器（加权 Gas + 时间熔断）、变量与局部作用域存储、`InputArbitrator`、Preflight 校验器、安全扫描器、自定义指令打包器、`InfoCatalog` / `ActionCatalog`、`IExternalPathingBridge`。
- **`ui-core/`（纯 Java 8 字节码目标，major version `52`）**：
  - **严禁导入**：任何 Minecraft 渲染类（`GuiGraphics`、`Screen` 等）、`org.lwjgl.*`、`com.google.gson.*`。
  - **职责**：指令视觉布局引擎、拖拽吸附状态机、画布平移缩放、撤销/重做栈、行内光标编辑、下拉面板、录键控件。所有绘制严格经由 `IRenderContext`。
- **`adapter-fabric-1.21.10/`（Java 21，Fabric Loader + Fabric API）**：
  - **职责**：实现 `IMcBridge`、`IRenderContext`、Mixin 输入与渲染挂钩、HUD 调试层、生命周期设置界面、安全警示界面、可选 Baritone 反射桥接。
  - **界面术语约束**：面向用户的界面文案统一使用“指令”“面板”，严禁出现“积木”“抽屉”。

---

## 三、协程虚拟机执行语义（Vizzy 模型）

- **活跃作用域**：每个存档/会话同时激活 **1 份脚本**，脚本内允许多个并发线程；支持保存/加载/导出脚本与可复用自定义指令（导出时自动内联依赖）。
- **调度频率**：严格同步客户端 **20 TPS**（`ClientTick`）。
- **性能护栏**：
  - 每刻加权 **Gas 预算**（默认 `100 gas/tick`：轻量操作 `1`、快捷栏/槽位扫描 `5~10`、射线/实体交互 `10`、世界方块扫描 `50`）。
  - 基于 `System.nanoTime()` 的硬墙钟时间熔断（默认 `1.5 ms/tick`，设置中可调 `0.5 ~ 3.0 ms/tick`）。
  - **全自动让出调度**：`for` / `repeat` 默认全速执行，`while` 仅在单轮无状态变化（如等待/轮询空转）时自动每刻让出一次；`wait until` 条件未满足时自动挂起；多刻视角转向（`ticks > 0`）自动等待完成，每刻仅生效一次的世界交互与单次点按（`hand` 使用主/副手、`block` 交互/放置/敲击、`interact entity`、`raw key` 点按、`mouse` 点击）自动让出 1 刻；`block [破坏方块]`（`BREAK`）跨刻持续挖掘直至方块破坏（急停、切世界/死亡或断线时自动调用 `stopBreakingBlock()` 中止）。独立 `yield` 与循环 `yield:ON/OFF` 开关已从 UI 移除，旧版 IR 仍向后兼容。
- **`for` 循环局部变量**：`for` 指令携带独立循环作用域局部变量（默认名 `i`），可从头部直接拖出引用胶囊在循环体内使用，不污染全局变量表。
- **5 种数据类型**：`NUMBER`（`double`）、`BOOLEAN`、`STRING`、`VECTOR3`（`x, y, z`）、`LIST`（定长 FIFO，默认容量 `1024`）。
- **错误处理规则**：
  - 除数为 `0` 或对 `0` 取模 → 返回 `0.0`。
  - 列表超出容量追加 → FIFO 淘汰索引 `0`；读取越界 → 返回默认值 + 调试警告；写入/删除越界 → 跳过 + 调试警告。
  - 旧版 `SELECT_ITEM` / `DROP_ITEM` 未找到物品 → 线程进入 `WAITING_ITEM` 状态并周期轮询（HUD 可见）。
  - 自定义指令最大递归深度为 **`64`** 帧；超限仅终止当前线程并标记错误状态。

---

## 四、四级输入仲裁、AHK 边界与视角数学规则

### 4.1 四级输入仲裁优先级（默认：`SCRIPT_FIRST`）

`急停熔断 (F8)` ＞ `逻辑动作模式` ＞ `AHK 物理键鼠模式` ＞ `冲突的玩家真实输入`

1. **脚本优先（`SCRIPT_FIRST`，默认）**：
   - 脚本占用的逻辑键强制生效（同时支持阻塞 `KEY_HOLD` 与非阻塞持久 `KEY_ACTION DOWN/UP/RELEASE_ALL`），仅抑制与其互斥的反向玩家真实键（例如脚本按住 `FORWARD` 时屏蔽玩家误按 `BACK`）；**不冲突的玩家操作照常放行**（例如手动跳跃、潜行、切视角）。
   - 脚本处于平滑转向 / `look at` 期间屏蔽玩家鼠标视角增量；转向结束后立刻无缝交还。
   - `KEY_ACTION(DOWN)`（`按下保持`）在线程自然结束后仍保持按下状态，允许跨线程通过 `松开按键` / `释放全部键` 释放；仅在显式 `stop thread`、运行时报错、触发 `F8` 急停，或切世界/死亡/断线时自动释放全部持久逻辑键，防止卡键。
   - **AHK 优先级低于逻辑动作**：若 `raw key` 目标物理键映射到当前被逻辑动作占用（或被抑制）的逻辑键，则跳过该物理键注入；平滑转向期间跳过低优先级相对鼠标偏移。
2. **玩家优先（`PLAYER_FIRST`，可在设置界面切换）**：
   - 传统兼容模式：玩家真实按键（同键或反向键）及鼠标移动立即覆盖脚本输入，线程本身继续运行。
3. **急停保底（不可覆盖）**：
   - `F8` 急停始终拥有最高优先级，立即终止全部线程、释放全部逻辑键与抑制位、解除鼠标屏蔽、释放全部 AHK 物理键鼠、中止进行中的持续破坏方块（`stopBreakingBlock()`），并联动取消外部寻路任务（如 Baritone）。

### 4.2 AHK 物理键鼠模拟边界

- 仅通过 `KeyboardHandler` / `MouseHandler` Invoker 注入 **Minecraft 游戏进程内部**输入管线，使用 `ThreadLocal` 合成标志防重入触发 MacroBlocks 自身快捷键（物理 `F8` 急停始终放行）。
- 绝不向操作系统发送系统级键鼠事件，并严格受窗口失焦暂停策略保护。

### 4.3 视角 `look` 越界规则

- **`Pitch`（俯仰角）**：绝对转向与相对偏移结果统一钳位（Clamp）到 **`[-90°, +90°]`**，避免视角翻转。
- **`Yaw`（偏航角）**：`绝对转向`（`ABSOLUTE`）与 `look at` 采用最短弧平滑插值（`wrapDegrees(target - start)`）；`相对偏移`（`RELATIVE`）按真实增量连续累加（不做 `wrapDegrees`），支持连续旋转及完整 `360°` 转向。

---

## 五、信息查询通用约定与槽位分区/异常保护

### 5.1 范围与冷却约定

- **全局范围参数 `-1`**：所有带“半径 / 距离”参数的查询指令（如 `find block`、`nearest`、`target`），传入 **`-1`**（或任意 `< 0` 数值）表示覆盖**当前客户端已加载的完整渲染范围**（上限按 `effectiveRenderDistance * 16` 格计算）。`find block` 在适配器层启用区块 Section `maybeHas` 剪枝与帧内时间保护（`1.2ms`），避免主线程卡顿。
- **物品冷却进度**：`INFO_ITEM` 的 `COOLDOWN` 统一返回 **`0.0 ~ 1.0`** 浮点数（`0.0` 可用，`1.0` 满冷却）。
- **实体触及上限**：`interact entity` 传入半径 `-1` 时按客户端最大实体交互距离执行，仍受原版距离校验约束。

### 5.2 两段式槽位分区编号（信息与动作统一）

- **`[背包]`（`PLAYER`）**：永远固定 **`0 ~ 40`**（`0~8` 快捷栏、`9~35` 主背包、`36~39` 护甲栏：靴/腿/胸/头、`40` 副手）。
- **`[容器]`（`CONTAINER`）**：永远从 **`0`** 开始，仅计入当前打开容器自身槽位（`slot.container != player.getInventory()`，如小箱子 `0~26`、大箱子 `0~53`、熔炉 `0~2`）。
- 信息指令 `INFO_HAND` 的 `CONTAINER_SLOTS` 返回当前打开容器总格数（未打开容器返回 `0`）。

### 5.3 定向搬运 `move slot` 与异常安全保护

- **`count = -1`（全部）**：目标为空整格移入；同类自动合并（余量留源格）；不同类且双方 `mayPlace` 允许时自动整格交换（`A ↔ B`）。
- **`count > 0`（指定数量）**：目标为空或同类有空余时精准拆移 `N` 个，余量留源格；不同类时取消并告警。
- **安全保护底线（不丢物品、不卡线程、光标无残留）**：

| 异常情况 | 处理策略 |
| :--- | :--- |
| 源格为空 / `A == B` / `count == 0` | 静默跳过（No-op） |
| `count` 大于源格数量 | 尽力搬运（有多少搬多少） |
| 目标格堆叠上限不足 | 填满至上限，多余物品自动放回源格 |
| 目标格物品不同且 `count > 0` | 取消本次操作并输出 `WARN` 日志 |
| `slot.mayPlace()` 校验不通过 | 取消操作并输出 `WARN` 日志 |
| 未打开容器访问 `[容器]` / 槽位越界 / 容器打开期间访问不可达护甲副手格 | 安全跳过并输出 `WARN` 日志 |
| 执行前光标已持有物品 | 先尝试归位到背包空格；无空格则拒绝执行并告警；执行结束始终确保光标清空 |

---

## 六、生命周期、版本隔离存储、安全扫描与外部寻路

- **生命周期策略（设置界面可配置）**：
  - 聊天/GUI 打开行为（默认：暂停世界输入输出 `PAUSE_WORLD_INPUTS`）
  - 窗口失焦 / Alt-Tab 行为（默认：暂停全部 `PAUSE`）
  - 切换世界 / 断开连接 / 玩家死亡（默认：停止全部线程并释放虚拟输入、物理模拟、持续破坏方块与外部寻路任务）
  - 输入仲裁优先级策略（默认：`SCRIPT_FIRST`，可切回 `PLAYER_FIRST`）
- **急停快捷键**：默认 **`F8`**，最高优先级，不可被脚本拦截或重入覆盖。
- **版本隔离存储（Tweakeroo 风格）**：脚本与自定义指令保存在 `.minecraft/config/<modid>/<mc_version>/scripts/` 与 `custom_blocks/` 下。
- **外部脚本安全扫描（`SecurityScanner`）**：
  - `CRITICAL`：`RUN_COMMAND`、`CHAT_ACTION`（`RUN_COMMAND`）
  - `HIGH`：`SEND_CHAT`、`CHAT_ACTION`（`SEND_CHAT`）、`SESSION_ACTION`（`DISCONNECT`）、`DROP_ITEM`
  - `MEDIUM`：`KEY_HOLD` / `KEY_PRESS` / `KEY_ACTION` 触发 `LogicalKey.DROP`
  - **不标敏**：`RAW_KEY`、`MOUSE_ACTION`、`MOUSE_MOVE`
  - 导入或首次运行含敏感指令/跨 MC 版本脚本时弹出确认警告框，确认后按 SHA-256 记录信任。
- **外部寻路扩展架构（`IExternalPathingBridge`）**：
  - `core` 定义纯 Java 8 零依赖接口；`adapter-fabric-1.21.10` 通过 `FabricLoader.isModLoaded("baritone")` 延迟探测反射对接，未安装 Baritone 时零依赖、零报错。
  - 断线、切世界、死亡、重载脚本或触发 `F8` 急停时自动调用 `cancel()`，防止脚本停止后角色仍继续寻路。
