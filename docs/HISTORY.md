# MacroBlocks 开发历程与后续规划

> 记录项目从架构搭建到各功能模块的完成进度及后续多版本演进路线。

---

## 已完成阶段

### M0：纯 Java 8 核心引擎与单元测试
- [x] 搭建多模块 Gradle 结构：`core`（纯 Java 8）、`ui-core`（纯 Java 8）、`adapter-fabric-1.21.10`（Java 21）。
- [x] 实现自研零依赖 JSON 解析/写出器、IR 解析/序列化器、20Hz 协程调度器（加权 Gas + `1.5ms` 熔断）。
- [x] 实现 5 种数据类型、除零/越界/等待物品/最大递归深度 64 错误规则及 `InputArbitrator`。
- [x] 编写 `MockMcBridge` 与全套 JUnit 单元测试。

### M1：Minecraft 1.21.10 Fabric 运行时闭环
- [x] 实现 `FabricMcBridge`、Mixin 输入挂钩、平滑视角插值控制器。
- [x] 支持版本隔离配置目录加载脚本、热键触发、调试 HUD 与最高优先级 `F8` 急停。

### M2：原生自绘可视化编程编辑器（MVP）
- [x] 通过 `GuiGraphicsRenderContext` 实现 `IRenderContext`。
- [x] 构建 `ui-core` 无限缩放平移画布、指令面板、拖拽吸附、行内编辑、撤销/重做与脚本保存加载。

### M3：自定义指令、安全扫描、Preflight 校验与生命周期设置
- [x] 实现选中指令/线程打包为自定义指令、导出依赖内联。
- [x] 实现 Preflight 物品/方块 ID 校验（红框高亮与一键替换建议）。
- [x] 实现外部脚本安全扫描器（`SecurityScanner`）与 SHA-256 信任库。
- [x] 实现生命周期与性能护栏设置界面（`LifecycleSettingsScreen`）。

### v0.1.0 发布与编辑器 UI 规范化改版
- [x] 对照 Vizzy 重构编辑器：七大类图标栏、方角/圆角/菱角三形状规范、悬停中文说明、独立注释栈与注释表达式、声音反馈、点击切换按钮。
- [x] 建立常驻 UI 设计规范 [BLOCK_DESIGN_SPEC.md](BLOCK_DESIGN_SPEC.md)（方案 A `15/19/23px`、方案 B `21px`、可见字高居中、缩放自适应吸附滞回、左侧复制按钮、单击插光标/双击全选、渲染层级 Z-Order）。
- [x] 修复 HiDPI 缩放下提示框右侧描边丢失问题（引入 `IRenderContext.nextLayer()` → `GuiGraphics.nextStratum()`）。
- [x] 发布 GitHub 仓库 `JyuNakaze/macroblocks` 与首个 Release `v0.1.0`（Jar-in-Jar 打包）。

### 信息模块聚合改版（18 条下拉式信息指令）
- [x] 落地统一纯符号类型徽标（`9×9px`）、1px 切角下拉触发框、胶囊右端方案 B 安全余量、与画布 1:1 等比缩放的展开面板（6 行上限 + 6px 滚动条 + 侧边中文说明）。
- [x] 新增 17 条聚合信息指令（`INFO_PLAYER` ~ `INFO_CLIENT_STATE`）并将 `IS_KEY_DOWN` 升级为下拉控件，全参数支持表达式嵌套与 `-1` 全渲染范围约定。
- [x] 适配器层实现统一方块+实体准星射线、`find block` Section 级剪枝与 `ClientMessageTracker`（聊天/ActionBar/Title 捕获）。

### 动作模块全面升级（v0.2.0）
- [x] 信息模块 `INFO_SLOT` 新增 `[背包 / 容器]` 区域下拉，`INFO_HAND` 新增 `CONTAINER_SLOTS`（容器总格数）。
- [x] 落地 **19 条**动作指令（含 `KEY_HOLD` 中文逻辑键下拉升级、方角块直角下拉触发框、支持多键组合与 `ESC` 录制的 `KEY_CAPTURE` 录键控件）。
- [x] 升级四级输入仲裁（默认 `SCRIPT_FIRST`：`F8 急停 > 逻辑动作 > AHK 物理键鼠 > 冲突玩家输入`，设置界面可切回 `PLAYER_FIRST`）。
- [x] 实现游戏进程内 AHK 物理键鼠模拟（`RawInputController`）、`look` 相对偏移 `Pitch` 钳位与 `Yaw` 连续累加、两段式分区定向搬运（`move slot` / `quick move`）及完整安全保护。
- [x] 预留零强依赖 Baritone 联动接口 `IExternalPathingBridge` 与 `BaritonePathingBridge`。
- [x] 新增全量指令参考手册 [INSTRUCTIONS_REFERENCE.md](INSTRUCTIONS_REFERENCE.md)，重构并统一 `docs/` 全部文档为中文。

### Baritone 联动指令接入（v0.2.0）
- [x] 自动探测 Baritone 模组（`baritone` / `baritone-meteor` / `baritone-api` 及类反射探测）；未安装时左侧面板置灰不可拖出并提示解锁条件。
- [x] 新增 **4 条动作指令**（`baritone goto`、`baritone mine`、`baritone task`、`baritone follow`）与 **1 条信息状态指令**（`baritone 运行中`），均不标为敏感指令。
- [x] `baritone mine` 字面量方块 ID 接入 Preflight 校验；运行时未检测到 Baritone 自动安全跳过并输出 `WARN` 日志。

### 编辑器体验、HUD、运算扩展与函数封装迭代（v0.2.0）
- [x] 退出与输入体验：`Esc` 未改动直退、有改动弹保存/不保存/取消确认框；`key [录键框] down` 改为实体物理键检测；物品/方块/药水/实体 ID 槽支持中文联想补全；收起/展开左侧面板保持画布指令屏幕位置不变。
- [x] 流程与 HUD：`display` 支持 `0.5×` 缩放调试 HUD、HTML 富文本渲染、停止输出 5 秒自动消隐并修复描边偏移；`join` 升级为 `text ( ) ( ) (+)` 立体按钮；`quick move from` 文案与 `for` 循环局部琥珀橙变量 `i` 颜色统一；支持 `Ctrl` 点选、右键框选与整体拖动。
- [x] `On` 顶帽与 Baritone 升级：触发方式/重入策略改为中文下拉与说明卡片，移除 `PARALLEL`，默认优先级 `0` 并支持点击录键；`baritone goto` 鞘翅巡航支持三界通用。
- [x] 全速自动让出调度（A 方案）与实际刻间速度：移除独立 `yield` 与循环 `yield:ON/OFF` 开关，改为 `while` 无进展自动让出与单刻交互自动让出 1 刻；`nav` 速度向量/速率改为实际刻间位移（`格/刻`，静止为 `0`）。
- [x] 按键持久与数学/向量运算：`KEY_ACTION(DOWN)` 在线程自然结束后仍保持按下并支持跨线程释放；`+`/`-`/`*`/`/` 支持 `VECTOR3` 多态，新增 `random to`、15 项数学单目函数、5 项单向量运算与 9 项双向量运算。
- [x] 函数封装重做：参照 Vizzy 实现两步创建向导（移除冗余 `例如:` 提示）、画布紫色定义顶帽与琥珀橙局部参数胶囊、所见即所得 `CALL_CUSTOM`、面板严格随当前脚本同步、删除时级联移除调用（已被使用时弹出确认框）及修复空参数槽崩溃（`EditorBlock.args`）。
- [x] 多目标挖掘与方块操作：`baritone mine` 支持 `(+)`/`(-)` 多目标槽（每槽支持中文方块联想搜索）及 `LIST` 列表输入，修复多 ID Preflight 校验；原 `interact block` 升级为 `block [右键交互/主手放置/副手放置/破坏方块/敲击一次]`，支持跨刻持续挖掘与急停/断线自动中止。
- [x] Mod Menu 适配与设置中文化（v0.2.0）：接入可选依赖 `ModMenuApi`（`16.0.1`）及中文模组元信息，重制像素风模组封面图标；设置界面与安全警告弹窗全面中文化，内置「快捷键设置」标签页支持修改/重置/解绑急停（默认 `F8`）、调试 HUD（默认 `F9`）与打开编辑器（默认 `K`），调试 HUD 动态同步绑定键名。

### v0.2.1：指令搜索、命令补全、保存体验统一与代码清理
- [x] 左侧指令搜索与 Brigadier 命令补全：左侧图标栏新增 `搜索指令`（🔍 / `Ctrl+F`），支持跨分类中英文搜索及下拉子项（如「饥饿」「破坏」「鞘翅」）直接预选拖出；`chat [执行命令]` 接入原版与 Fabric 客户端 Brigadier 命令树（实时局部补全、参数用法提示、红框报错与静态 Preflight 语法检查）。
- [x] 统一保存与信任流程：编辑器内保存（菜单「保存脚本」、`Esc -> 保存`、`Ctrl+S`）统一执行保存 + 自动信任 + 激活，且 `closeEditor()` 不再覆盖安全弹窗。
- [x] 问题修复：修复变量重命名丢弃自定义函数签名与坐标、切世界/死亡设置未控制按键与视角释放、切换脚本漏停持续挖掘、`PreflightValidator` 未校验 `INFO_TARGET` 等 4 项问题。
- [x] 代码审查与彻底清理：移除菜单中冗余的「封装自定义指令」「导出内联脚本」按钮及旧版 M1~M3 外部 `custom_blocks/` 库、死配置字段（`autoYield` / `maxParallelInstancesPerThread` / `itemPollIntervalTicks`）、Fabric `"Hello Fabric world!"` 模板入口与全部旧版指令枚举（7 个旧 `BlockOp`、25 个旧 `ExprOp` 及 `WAITING_ITEM` 状态），并升级内置默认示例脚本 `auto_walk_and_eat.json` 至现代指令集。

---

## 后续规划

### M4：多版本适配与发布
- [ ] 将 `adapter-*` 工程迁移至 Stonecutter，扩展支持 `1.20.1`、`1.21.x` 及后续版本。
- [ ] 新增独立 Legacy 适配器支持 `1.12.2`（直接复用纯 Java 8 的 `core` 与 `ui-core`）。
- [x] 发布 `v0.2.0` Release。
- [x] 发布 `v0.2.1` Release。
