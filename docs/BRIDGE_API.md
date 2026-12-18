# Adapter Interfaces (`core` <-> Minecraft)

## 1. IMcBridge (Implemented per MC Version)
Keep this interface thin (~18 methods for MVP):

### Input & Camera
- `void setVirtualKeyState(LogicalKey key, boolean down)`
- `boolean isRealKeyDown(LogicalKey key)`
- `void selectHotbarSlot(int slotIndex)` (0..8)
- `void requestSmoothLook(float targetYaw, float targetPitch, int durationTicks)`
- `boolean wasPlayerMouseMovedThisTick()`

### Player & World Read
- `Vec3d getPlayerPos()`
- `float getPlayerYaw()`, `float getPlayerPitch()`
- `float getPlayerHealth()`, `int getPlayerHunger()`
- `int findHotbarSlotByItemId(String itemId)` (returns -1 if absent)
- `int findInventorySlotByItemId(String itemId)`
- `boolean isValidItemId(String itemId)` (Registry check for Preflight Validator)
- `boolean isValidBlockId(String blockId)`
- `String getTargetedBlockId(double maxDistance)`

### System & Observability
- `boolean isGuiOpen()`, `boolean isWindowFocused()`
- `void showClientLog(String message, LogLevel level)`
- `String getMinecraftVersion()`
- `Path getVersionedConfigDir()`

## 2. IRenderContext (For Native Self-Drawn GUI in `ui-core`)
Minimal 2D rendering primitives implemented by MC `GuiGraphics` in 1.21.10:
- `void fillRect(int x, int y, int w, int h, int argb)`
- `void drawBorder(int x, int y, int w, int h, int argb, int thickness)`
- `void drawLine(int x1, int y1, int x2, int y2, int argb)`
- `void drawText(String text, int x, int y, int argb, boolean shadow)`
- `int measureTextWidth(String text)`
- `int getFontHeight()`
- `void enableScissor(int x, int y, int w, int h)`
- `void disableScissor()`
- `void pushMatrix()`, `void popMatrix()`, `void translate(float x, float y)`, `void scale(float sx, float sy)`