# MacroBlocks

A visual block-based macro programming mod for Minecraft (`1.21.10`, Fabric Loader `0.20.1`, Fabric API `0.138.4+1.21.10`), built with a strict version-agnostic multi-module architecture.

## Module Architecture

- **`core`** (Pure Java 8 — zero Minecraft/Fabric dependencies):
  - JSON IR parser/serializer (`ScriptIr`, `IrParser`, `IrSerializer`)
  - 20Hz cooperative coroutine scheduler with weighted gas metering and 1.5ms per-tick budget circuit breaker
  - 5 value types (`MacroValue` / `ValueType`), `InputArbitrator`, and preflight validator
- **`ui-core`** (Pure Java 8 — zero Minecraft rendering dependencies):
  - WYSIWYG visual block editor controller (`BlockEditorController`)
  - Infinite zoom/pan canvas with zoom-adaptive snap targets
  - Shape-typed instructions and expressions (square statements, capsule values, diamond booleans)
  - Live inline editing with cursor positioning, drag/drop detaching & commenting, and Chinese hover tooltips
- **`adapter-fabric-1.21.10`** (Java 21, Fabric `1.21.10`):
  - `McBridge` client adapter and Fabric Mixins
  - HiDPI-scaled `GuiGraphicsRenderContext` integration (`MacroEditorScreen`)
  - Script repository, lifecycle settings screen, and security warning screen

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

- [Architecture](docs/ARCHITECTURE.md)
- [IR Schema](docs/IR_SCHEMA.md)
- [Bridge API](docs/BRIDGE_API.md)
- [Milestones](docs/MILESTONES.md)
- [Block Design Spec](docs/BLOCK_DESIGN_SPEC.md)

## License

Available under the [CC0 1.0 Universal](LICENSE) license.
