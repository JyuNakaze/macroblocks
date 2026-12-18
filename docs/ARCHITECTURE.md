# Project Architecture & Hard Constraints

## 1. Project Overview
A client-side Minecraft visual block-based automation mod inspired by Vizzy (Juno: New Origins).
Players program multi-threaded automation logic using an in-game native self-drawn block GUI, triggered by hotkeys or events.

## 2. Module Separation (HARD RULE)
The repository MUST maintain strict decoupling for future multi-version support (1.12.2 ~ 26.xx):
- `core/` (Pure Java 8 bytecode target):
  - FORBIDDEN: Any import of `net.minecraft.*`, `net.fabricmc.*`, `org.lwjgl.*`, or Gson/MC-version-specific internals if avoidable (use pure standard Java + minimal self-contained JSON parser or standard Gson).
  - Contains: Script IR model, Thread/Coroutine VM, Scheduler (20Hz + Gas + Time Cutoff), Variable & Scope Store, Input Arbitrator, Preflight Validator, Security Scanner.
- `ui-core/` (Pure Java 8 bytecode target):
  - FORBIDDEN: Any MC rendering class (`GuiGraphics`, `Screen`, etc.).
  - Contains: Block visual layout engine, drag-and-drop snapping, canvas pan/zoom, undo/redo stack, widget state machine. Renders strictly through `IRenderContext`.
- `adapter-fabric-1.21.10/` (Java 21, Fabric Loader + Fabric API):
  - Implements `IMcBridge`, `IRenderContext`, Mixin input hooks, HUD overlay, and Mod configuration screen.
  - First milestone target: Minecraft 1.21.10 (Fabric).

## 3. Execution Engine Semantics (Vizzy Model)
- **Active Scope**: One active Script per save/session; multiple concurrent Threads inside one Script; supports save/load/manage scripts and reusable Custom Blocks.
- **Tick Rate**: Strictly synced to 20 TPS (ClientTick).
- **Performance Guardrails**:
  - Weighted Gas budget per tick (default 100 gas/tick; lightweight ops = 1, inventory/raycast = 5-10, world scan = 50+).
  - Hard wall-clock cutoff via `System.nanoTime()`: default 1.5 ms/tick (configurable up to 3.0 ms/tick).
  - Implicit Auto-Yield on `while`/`repeat` loop back-edge and `wait until` unless explicit fast-loop flag is set.
- **Data Types**: `NUMBER` (double), `BOOLEAN`, `STRING`, `VECTOR3` (x, y, z), `LIST` (capped FIFO capacity, default 1024).
- **Error Handling**:
  - Divide or modulo by 0 -> returns `0.0`.
  - List append beyond max capacity -> overwrites/evicts oldest item (index 0). Index read OOB -> default value + debug warning; index write OOB -> no-op + debug warning.
  - Item not found -> thread enters `WAITING_ITEM` state (blocks progression, polls periodically, shows visible HUD status).
  - Max recursion depth -> 64 frames; exceeding halts only that thread with an error badge.

## 4. Input Arbitration & Smooth Camera
- **Player Always Wins**: Virtual inputs NEVER overwrite or cancel real player inputs. On key conflict, real player input takes precedence; the virtual thread keeps running without emitting the conflicted key.
- **Smooth Camera**: Script emits high-level rotation target/duration at 20Hz; adapter interpolates smoothly per Render Frame (`partialTick`). Any real mouse delta exceeding micro-deadzone immediately yields camera control to the player.

## 5. Lifecycle, Storage & Security
- **Lifecycle Policies (User Configurable)**:
  - Chat/GUI open behavior (default: pause world key outputs).
  - Window unfocused / Alt-Tab behavior (default: pause).
  - World change / server disconnect / player death (default: stop all threads and release all virtual state).
- **Kill Switch**: Hardcoded highest-priority emergency stop hotkey (configurable, default `F8`) to halt all threads and clear all virtual inputs immediately.
- **Storage (Tweakeroo-style Version Isolation)**:
  - Scripts saved per version directory (`.minecraft/config/<modid>/<mc_version>/scripts/` and `custom_blocks/`).
- **External Script Safety**:
  - Importing scripts scans for sensitive blocks (`send_chat`, `run_command`, `drop_item`) and prompts a security warning dialog before first run.