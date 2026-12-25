# MacroBlocks

A visual block-based macro programming mod for Minecraft (`1.21.10`, Fabric Loader `0.20.1`, Fabric API `0.138.4+1.21.10`), built with a strict version-agnostic multi-module architecture. Latest version: `v0.2.1`.

## Module Architecture

- **`core`** (Pure Java 8 — zero Minecraft/Fabric dependencies):
  - JSON IR parser/serializer (`ScriptIr`, `IrParser`, `IrSerializer`)
  - 20Hz cooperative coroutine scheduler with weighted gas metering and 1.5ms per-tick budget circuit breaker
  - 5 value types (`MacroValue` / `ValueType`), `InputArbitrator`, and preflight validator
- **`ui-core`** (Pure Java 8 — zero Minecraft rendering dependencies):
  - WYSIWYG visual block editor controller (`BlockEditorController`)
  - Infinite zoom/pan canvas with zoom-adaptive snap targets
  - Shape-typed instructions and expressions (square statements, capsule values, diamond booleans)
  - Live inline editing with cursor positioning, drag/drop detaching & commenting, cross-category Chinese/English instruction search (`Ctrl+F`), inline ID/command autocomplete, and Chinese hover tooltips
- **`adapter-fabric-1.21.10`** (Java 21, Fabric `1.21.10`):
  - `McBridge` client adapter and Fabric Mixins
  - HiDPI-scaled `GuiGraphicsRenderContext` integration (`MacroEditorScreen`)
  - Brigadier command assist (`CommandAssistService`) with live suggestions, usage hints, and error diagnostics
  - Optional Mod Menu and Baritone integration, built-in keybinding editor, and rich-text debug HUD
  - Script repository, lifecycle settings screen, and security warning screen

## What's New in v0.2.1

- **Instruction Search**: Added cross-category Chinese/English search (`Ctrl+F`) in the left toolbox rail, including dropdown sub-options (e.g., hunger, break, elytra) ready to drag out directly.
- **Brigadier Command Assist**: `chat [执行命令]` now integrates with native Minecraft and Fabric client Brigadier command trees for live local completion, usage hints, red-border error highlighting, and static Preflight syntax checks.
- **Unified Save & Trust Flow**: Saving from the editor menu, `Esc -> Save`, or `Ctrl+S` now consistently saves, trusts, and activates the script, and `closeEditor()` no longer overwrites security warning prompts.
- **Bug Fixes & Cleanup**: Fixed variable renaming dropping custom function signatures/coordinates, world-change/death settings not governing key/camera release, script switching leaving continuous block breaking active, and `PreflightValidator` skipping `INFO_TARGET`; removed redundant legacy menu actions, external `custom_blocks/` library code, dead config fields, Fabric template entrypoint, and deprecated `BlockOp`/`ExprOp`/`WAITING_ITEM` enums, and updated the default `auto_walk_and_eat.json` example script.

See [开发历程与后续规划](docs/HISTORY.md) for the full changelog.

## Build & Test

Requires **JDK 21**.

```bash
# Run core & ui-core tests and build the Fabric 1.21.10 mod
./gradlew :core:test :ui-core:test :adapter-fabric-1.21.10:build

# Or run the full Gradle build
./gradlew build
```

On Windows PowerShell, use `.\gradlew.bat`.

## Documentation

- [项目架构与运行时规范](docs/ARCHITECTURE.md)
- [IR JSON 格式规范](docs/IR_SCHEMA.md)
- [跨版本桥接接口](docs/BRIDGE_API.md)
- [指令外观与交互设计规范（纯 UI）](docs/BLOCK_DESIGN_SPEC.md)
- [全指令参考手册](docs/INSTRUCTIONS_REFERENCE.md)
- [开发历程与后续规划](docs/HISTORY.md)

## License

Available under the [CC0 1.0 Universal](LICENSE) license.
