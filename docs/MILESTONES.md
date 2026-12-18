# Development Milestones

## M0: Pure Java Core Engine & Unit Tests (No MC Dependency)
- Implement `core/` IR parser, VM coroutine scheduler (20Hz, Gas, 1.5ms cutoff), all 5 data types, error rules (div0=0, recursion<=64, waiting-item state, FIFO list), and `InputArbitrator`.
- Pass JUnit tests using a `MockMcBridge` covering priority conflict, player override, reentry policies, and infinite-loop protection.

## M1: Minecraft 1.21.10 Fabric Runtime Loop (No Block Editor Yet)
- Set up Gradle multi-project (`core`, `ui-core`, `adapter-fabric-1.21.10`).
- Implement `IMcBridge` and Mixin key-merging hook (`real || (virtual && !conflict)`).
- Load hand-written JSON scripts from versioned config dir, trigger via hotkey, render minimal debug HUD (active threads, current block, waiting status, ms/tick), and verify `F8` Kill Switch.

## M2: Native Self-Drawn Block GUI (MVP)
- Implement `IRenderContext` via 1.21.10 `GuiGraphics`.
- Build `ui-core` canvas: toolbox palette, block rendering (hat/statement/C-block/expression), drag-and-snap insertion, parameter inline editing, pan/zoom, save/load scripts.

## M3: Custom Blocks, Safety & Cross-Version Import
- Add "Package thread/selection as Custom Block" + dependency inlining on export.
- Add Preflight ID Validator (highlight unknown IDs in red with quick-replace UI).
- Add External Script Security Scanner (chat/command/drop warnings) and full Lifecycle settings screen.

## M4: Multi-Version Expansion
- Migrate `adapter-*` structure to Stonecutter for 1.20.1 / 1.21.x / 26.x, then add standalone Legacy adapter for 1.12.2 reusing `core` and `ui-core`.