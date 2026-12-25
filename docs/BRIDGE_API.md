# 跨版本桥接接口规范（`core` / `ui-core` ↔ Minecraft 适配器）

> 本文档列出纯 Java 8 核心层与各 Minecraft 版本适配器之间的完整接口契约。后续移植至 `1.20.1`、`1.12.2` 或更新版本时，只需按本清单实现对应适配器类。
>
> **相关文档**：架构红线与仲裁/槽位规则见 [ARCHITECTURE.md](ARCHITECTURE.md)；纯 UI 外观与交互规范见 [BLOCK_DESIGN_SPEC.md](BLOCK_DESIGN_SPEC.md)。

---

## 一、`IMcBridge`（由各 MC 版本适配器实现）

带“（默认实现）”标记的方法在接口中提供 Java 8 `default` 方法，确保旧版本最小适配器也能平滑编译。

### 1. 输入控制、冲突抑制与相机视角
- `void setVirtualKeyState(LogicalKey key, boolean down)`
- `boolean isRealKeyDown(LogicalKey key)`
- `boolean isPhysicalKeyComboDown(String keyCombo)`（默认实现：检测实体物理单键或组合键是否全部按下）
- `void setSuppressedRealKey(LogicalKey key, boolean suppressed)`（默认实现：`SCRIPT_FIRST` 模式下屏蔽与脚本互斥的玩家真实反向键）
- `void selectHotbarSlot(int slotIndex)`（`0 ~ 8`）
- `void requestSmoothLook(float targetYaw, float targetPitch, int durationTicks)`（`Yaw` 最短弧，`Pitch` 钳位 `[-90, 90]`）
- `void requestSmoothLookRelative(float deltaYaw, float deltaPitch, int durationTicks)`（默认实现：`Yaw` 连续累加，`Pitch` 钳位 `[-90, 90]`）
- `void requestLookAt(Vec3d targetPos, int durationTicks)`（默认实现：按眼睛到目标坐标计算并平滑转向）
- `void setScriptCameraActive(boolean active)`（默认实现：通知适配器在 `SCRIPT_FIRST` 转向期间屏蔽真实鼠标增量）
- `void setCameraPerspective(String perspective)`（默认实现：`FIRST_PERSON` / `THIRD_PERSON_BACK` / `THIRD_PERSON_FRONT`）
- `boolean wasPlayerMouseMovedThisTick()`

### 2. 游戏内 AHK 物理键鼠模拟（默认实现）
- `void sendRawKeyCombo(String combo, String mode)`（`TAP` / `DOWN` / `UP` / `RELEASE_ALL`；受逻辑动作更高优先级守卫）
- `void sendRawMouseAction(String button, String mode)`（`LEFT` / `RIGHT` / `MIDDLE` / `SCROLL_UP` / `SCROLL_DOWN`；`CLICK` / `DOWN` / `UP`）
- `void sendRawMouseMove(double x, double y, String mode)`（`RELATIVE` / `ABSOLUTE`）
- `void releaseAllRawInputs()`

### 3. 槽位搬运与容器控制（默认实现）
- `void moveSlotItems(String fromRegion, int fromSlot, String toRegion, int toSlot, int count)`（`PLAYER 0~40` / `CONTAINER 0~N-1`；`count = -1` 为全部）
- `void quickMoveSlot(String region, int slotIndex)`（`Shift+左键` 快速转移）
- `int getOpenContainerSlotCount()`（未打开容器返回 `0`，小箱子 `27`，大箱子 `54`）

### 4. 世界、方块与实体交互（默认实现）
- `void performHandAction(String mode)`（`USE_MAIN` / `USE_OFF` / `STOP_USE`）
- `void interactBlockAt(Vec3d pos, String face)`（`AUTO` / `UP` / `DOWN` / `NORTH` / `SOUTH` / `EAST` / `WEST`）
- `boolean performBlockAction(Vec3d pos, String face, String action)`（默认实现：`INTERACT` / `PLACE_MAIN` / `PLACE_OFF` / `BREAK` / `PUNCH`；仅当多刻 `BREAK` 尚未完成时返回 `true`）
- `void stopBreakingBlock()`（默认实现：取消脚本触发的持续破坏方块操作；在急停、切世界/死亡与断线时自动调用）
- `void interactNearestEntity(String category, double radius, String action)`（6 类实体；`ATTACK` / `INTERACT_MAIN` / `INTERACT_OFF`）

### 5. 玩家与世界基础读取（兼容旧版）
- `Vec3d getPlayerPos()`
- `float getPlayerYaw()`, `float getPlayerPitch()`
- `float getPlayerHealth()`, `int getPlayerHunger()`
- `int findHotbarSlotByItemId(String itemId)`（未找到返回 `-1`）
- `int findInventorySlotByItemId(String itemId)`（未找到返回 `-1`）
- `boolean isValidItemId(String itemId)`（供 Preflight 校验器调用）
- `boolean isValidBlockId(String blockId)`
- `String getTargetedBlockId(double maxDistance)`

### 6. 聚合信息查询（默认实现，对应 `InfoCatalog`）
- `MacroValue queryPlayerInfo(String prop)`
- `MacroValue queryNavInfo(String prop)`
- `boolean queryPlayerState(String prop)`
- `double queryEffectInfo(String effectId, String prop)`
- `boolean hasStatusEffect(String effectId)`
- `MacroValue queryHandInfo(String prop)`（含 `CONTAINER_SLOTS`）
- `MacroValue queryArmorInfo(String armorSlot, String prop)`
- `MacroValue querySlotInfo(int slotIndex, String prop)`
- `MacroValue querySlotInfo(String region, int slotIndex, String prop)`（`PLAYER` / `CONTAINER` 分区查询）
- `double queryItemInfo(String itemId, String prop)`（`COOLDOWN` 返回 `0.0 ~ 1.0`）
- `MacroValue queryTargetInfo(String prop, double maxDistance)`（`< 0` 为全渲染范围）
- `MacroValue queryBlockAtInfo(Vec3d pos, String prop)`
- `boolean queryBlockStateAt(Vec3d pos, String prop)`
- `MacroValue queryFindBlock(String blockId, double radius, String prop)`（`< 0` 为全渲染范围；适配器应做 Section 剪枝与预算保护）
- `MacroValue queryNearestEntity(String category, double radius, String prop)`（`< 0` 为全渲染范围）
- `boolean queryNearestEntityState(String category, double radius, String prop)`（`< 0` 为全渲染范围）
- `MacroValue queryWorldInfo(String prop)`
- `boolean queryClientState(String prop)`

### 7. 敏感动作、本地反馈、补全与系统观测
- `boolean isGuiOpen()`, `boolean isWindowFocused()`
- `void showClientLog(String message, LogLevel level)`
- `void setHudDisplay(String key, MacroValue value)`（默认实现：在调试 HUD 中更新指定键的显示内容，支持标量与列表）
- `void clearHudDisplays()`（默认实现：清空全部 HUD 自定义显示行）
- `String getMinecraftVersion()`
- `Path getVersionedConfigDir()`
- `void sendChatMessage(String message)`（默认实现）
- `void runCommand(String command)`（默认实现）
- `void performSessionAction(String mode)`（默认实现：`DISCONNECT` / `RESPAWN`）
- `void showLocalNotification(String mode, String text)`（默认实现：`ACTION_BAR` / `TITLE` / `SUBTITLE` / `CLIPBOARD`）
- `void playLocalSound(String soundKey, float volume, float pitch)`（默认实现）
- `void performClientUtility(String mode)`（默认实现：`SCREENSHOT` / `CLOSE_SCREEN` / `CLEAR_TITLES`）
- `List<String> suggestItemIds(String query, int limit)`（默认实现）
- `List<String> suggestBlockIds(String query, int limit)`（默认实现）
- `IExternalPathingBridge getExternalPathing()`（默认返回 `IExternalPathingBridge.NOOP`）

---

## 二、`IExternalPathingBridge`（外部寻路可选扩展接口）

位于 `core/src/main/java/com/macroblocks/core/bridge/IExternalPathingBridge.java`，内置 `NOOP` 单例；`adapter-fabric-1.21.10` 中通过 `BaritonePathingBridge` 以零强依赖反射对接 Baritone。

- `boolean isAvailable()`：检测外部寻路模组是否已加载
- `boolean isActive()`：检测当前是否正在寻路/执行任务
- `boolean executeCommand(String command)`：下发外部寻路命令
- `void cancel()`：取消全部进行中的外部寻路任务（在停脚本、`F8` 急停、断线/切世界/死亡时自动调用）

---

## 三、`IRenderContext`（`ui-core` 原生自绘抽象）

位于 `ui-core/src/main/java/com/macroblocks/uicore/render/IRenderContext.java`，在 1.21.10 中由 `GuiGraphicsRenderContext` 实现。

- `void fillRect(int x, int y, int w, int h, int argb)`
- `void drawBorder(int x, int y, int w, int h, int argb, int thickness)`
- `void drawLine(int x1, int y1, int x2, int y2, int argb)`
- `void drawText(String text, int x, int y, int argb, boolean shadow)`
- `int measureTextWidth(String text)`
- `int getFontHeight()`
- `void enableScissor(int x, int y, int w, int h)`
- `void disableScissor()`
- `void pushMatrix()`, `void popMatrix()`, `void translate(float x, float y)`, `void scale(float sx, float sy)`
- `default void nextLayer()`：提示适配器将后续绘制推进至严格更高的渲染层（1.21.10 对应 `GuiGraphics.nextStratum()`），防止 HiDPI 缩放下批处理重排导致弹窗/提示框描边丢失。

---

## 四、`IEditorHost`（编辑器宿主回调接口）

除文件读写、预检校验、自定义指令封装、音效播放与 `isBaritoneAvailable()` 外，还提供：
- `default List<GameIdSuggestion> suggestGameIds(GameIdCategory category, String query, int limit)`：按类别（`ITEM` / `BLOCK` / `EFFECT` / `ENTITY` / `ALL`）提供支持中文显示名与英文 ID 模糊匹配的注册表补全列表（1.21.10 中由 `GameIdRegistryIndex` 缓存当前语言映射）。
