# Script IR JSON Schema (v1)

## Top-Level Structure
- `schemaVersion`: Integer (current: `1`).
- `mcVersion`: String (e.g., `"1.21.10"`), used for cross-version import warning.
- `scriptName`: String.
- `variables`: Script-level shared variables (`name`, `type`, `initialValue`).
- `customBlocks`: Inlined custom block definitions referenced by this script (for safe sharing).
- `threads`: Array of executable threads, each starting with an `onStart` hat block.

## OnStart Hat Configuration
- `triggerType`: `"HOTKEY"` | `"ON_SCRIPT_LOAD"` | `"ON_MESSAGE"` | `"ON_CONDITION"`
- `hotkey`: String (logical key name, e.g., `"key.keyboard.r"`).
- `reentryPolicy`: `"TOGGLE"` | `"RESTART"` | `"IGNORE"` | `"PARALLEL"`
- `priority`: Integer (`0` = Low, `5` = Normal, `10` = High). Higher priority wins key/hotbar/camera locks among virtual threads.

## Minimal Example Script (Auto-Eat + Hold Forward)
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
      "name": "Toggle Walk",
      "onStart": {
        "triggerType": "HOTKEY",
        "hotkey": "key.keyboard.g",
        "reentryPolicy": "TOGGLE",
        "priority": 5
      },
      "body": [
        {
          "id": "blk_1",
          "op": "WHILE",
          "autoYield": true,
          "condition": { "op": "CONST_BOOL", "value": true },
          "do": [
            { "id": "blk_2", "op": "KEY_HOLD", "key": "FORWARD", "ticks": 1 }
          ]
        }
      ]
    },
    {
      "id": "thread_eat",
      "name": "Auto Eat Guard",
      "onStart": {
        "triggerType": "ON_SCRIPT_LOAD",
        "reentryPolicy": "IGNORE",
        "priority": 10
      },
      "body": [
        {
          "id": "blk_10",
          "op": "WHILE",
          "autoYield": true,
          "condition": { "op": "CONST_BOOL", "value": true },
          "do": [
            {
              "id": "blk_11",
              "op": "WAIT_UNTIL",
              "condition": {
                "op": "LT",
                "left": { "op": "GET_PLAYER_HUNGER" },
                "right": { "op": "GET_VAR", "name": "hunger_threshold" }
              }
            },
            {
              "id": "blk_12",
              "op": "SELECT_ITEM",
              "itemId": "minecraft:cooked_beef"
            },
            { "id": "blk_13", "op": "KEY_HOLD", "key": "USE", "ticks": 36 }
          ]
        }
      ]
    }
  ]
}