package com.macroblocks.core.ir;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.json.JsonParseException;
import com.macroblocks.core.json.JsonParser;
import com.macroblocks.core.json.JsonValue;
import com.macroblocks.core.value.MacroList;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Parses and validates Script IR v1 JSON documents into immutable AST objects.
 */
public final class IrParser {
    private IrParser() {
    }

    public static ScriptIr parse(String json) {
        JsonValue root;
        try {
            root = JsonParser.parse(json);
        } catch (JsonParseException e) {
            throw new IrParseException("Invalid JSON in script IR: " + e.getMessage(), e);
        }
        if (!root.isObject()) {
            throw new IrParseException("Root IR value must be a JSON object");
        }

        int schemaVersion = requireInt(root, "schemaVersion");
        if (schemaVersion != ScriptIr.CURRENT_SCHEMA_VERSION) {
            throw new IrParseException("Unsupported schemaVersion: " + schemaVersion);
        }

        String mcVersion = optionalString(root, "mcVersion", "");
        String scriptName = requireNonEmptyString(root, "scriptName");

        List<VariableDef> variables = parseVariables(root.get("variables"));
        List<CustomBlockDef> customBlocks = parseCustomBlocks(root.get("customBlocks"));
        List<ThreadDef> threads = parseThreads(root.get("threads"));
        List<FloatingStackDef> disabledStacks = parseFloatingStacks(root.get("disabledStacks"));
        List<FloatingExprDef> disabledExprs = parseFloatingExprs(root.get("disabledExprs"));

        return new ScriptIr(schemaVersion, mcVersion, scriptName, variables, customBlocks, threads, disabledStacks, disabledExprs);
    }

    private static List<VariableDef> parseVariables(JsonValue node) {
        if (node == null || node.isNull()) {
            return Collections.emptyList();
        }
        if (!node.isArray()) {
            throw new IrParseException("'variables' must be an array");
        }
        List<VariableDef> list = new ArrayList<VariableDef>();
        for (JsonValue item : node.asArray()) {
            if (!item.isObject()) {
                throw new IrParseException("Variable definition must be an object");
            }
            String name = requireNonEmptyString(item, "name");
            ValueType type = parseEnum(ValueType.class, requireNonEmptyString(item, "type"), "variable type");
            int maxCapacity = optionalInt(item, "maxCapacity", MacroList.DEFAULT_MAX_CAPACITY);
            MacroValue initial = parseInitialValue(type, item.get("initialValue"), maxCapacity);
            list.add(new VariableDef(name, type, initial));
        }
        return list;
    }

    private static MacroValue parseInitialValue(ValueType type, JsonValue raw, int listCapacity) {
        if (raw == null || raw.isNull()) {
            if (type == ValueType.LIST) {
                return MacroValue.ofList(new MacroList(listCapacity));
            }
            return MacroValue.defaultFor(type);
        }
        switch (type) {
            case NUMBER:
                if (!raw.isNumber()) {
                    throw new IrParseException("NUMBER initialValue must be a number");
                }
                return MacroValue.ofNumber(raw.asDouble());
            case BOOLEAN:
                if (!raw.isBoolean()) {
                    throw new IrParseException("BOOLEAN initialValue must be a boolean");
                }
                return MacroValue.ofBoolean(raw.asBoolean());
            case STRING:
                if (!raw.isString()) {
                    throw new IrParseException("STRING initialValue must be a string");
                }
                return MacroValue.ofString(raw.asString());
            case VECTOR3:
                return MacroValue.ofVector3(parseVector3Literal(raw));
            case LIST:
                if (!raw.isArray()) {
                    throw new IrParseException("LIST initialValue must be an array");
                }
                MacroList list = new MacroList(listCapacity);
                for (JsonValue element : raw.asArray()) {
                    list.append(parseDynamicLiteral(element));
                }
                return MacroValue.ofList(list);
            default:
                return MacroValue.defaultFor(type);
        }
    }

    private static Vec3d parseVector3Literal(JsonValue raw) {
        if (raw.isObject()) {
            double x = optionalDouble(raw, "x", 0.0);
            double y = optionalDouble(raw, "y", 0.0);
            double z = optionalDouble(raw, "z", 0.0);
            return new Vec3d(x, y, z);
        }
        if (raw.isArray()) {
            List<JsonValue> arr = raw.asArray();
            if (arr.size() != 3 || !arr.get(0).isNumber() || !arr.get(1).isNumber() || !arr.get(2).isNumber()) {
                throw new IrParseException("VECTOR3 array initialValue must contain exactly 3 numbers");
            }
            return new Vec3d(arr.get(0).asDouble(), arr.get(1).asDouble(), arr.get(2).asDouble());
        }
        throw new IrParseException("VECTOR3 initialValue must be {x,y,z} or [x,y,z]");
    }

    private static MacroValue parseDynamicLiteral(JsonValue raw) {
        if (raw == null || raw.isNull()) {
            return MacroValue.ofNumber(0.0);
        }
        switch (raw.getKind()) {
            case NUMBER:
                return MacroValue.ofNumber(raw.asDouble());
            case BOOLEAN:
                return MacroValue.ofBoolean(raw.asBoolean());
            case STRING:
                return MacroValue.ofString(raw.asString());
            case OBJECT:
                if (raw.has("x") || raw.has("y") || raw.has("z")) {
                    return MacroValue.ofVector3(parseVector3Literal(raw));
                }
                throw new IrParseException("Unsupported object literal inside list");
            case ARRAY:
                MacroList nested = new MacroList();
                for (JsonValue el : raw.asArray()) {
                    nested.append(parseDynamicLiteral(el));
                }
                return MacroValue.ofList(nested);
            default:
                return MacroValue.ofNumber(0.0);
        }
    }

    private static List<CustomBlockDef> parseCustomBlocks(JsonValue node) {
        if (node == null || node.isNull()) {
            return Collections.emptyList();
        }
        if (!node.isArray()) {
            throw new IrParseException("'customBlocks' must be an array");
        }
        List<CustomBlockDef> result = new ArrayList<CustomBlockDef>();
        for (JsonValue item : node.asArray()) {
            result.add(parseCustomBlockDef(item));
        }
        return result;
    }

    static CustomBlockDef parseCustomBlockDef(JsonValue item) {
        if (item == null || !item.isObject()) {
            throw new IrParseException("Custom block definition must be an object");
        }
        String name = requireNonEmptyString(item, "name");
        List<CustomBlockParam> params = new ArrayList<CustomBlockParam>();
        JsonValue paramsVal = item.get("params");
        if (paramsVal != null && !paramsVal.isNull()) {
            if (!paramsVal.isArray()) {
                throw new IrParseException("Custom block 'params' must be an array");
            }
            for (JsonValue p : paramsVal.asArray()) {
                if (p.isString()) {
                    params.add(new CustomBlockParam(p.asString(), ValueType.NUMBER));
                } else if (p.isObject()) {
                    String pName = requireNonEmptyString(p, "name");
                    String pTypeRaw = optionalString(p, "type", "NUMBER");
                    ValueType pType = parseEnum(ValueType.class, pTypeRaw, "custom block param type");
                    params.add(new CustomBlockParam(pName, pType));
                } else {
                    throw new IrParseException("Invalid custom block param entry");
                }
            }
        }
        List<CustomBlockPart> signatureParts = new ArrayList<CustomBlockPart>();
        JsonValue sigVal = item.get("signature");
        if (sigVal != null && sigVal.isArray()) {
            for (JsonValue s : sigVal.asArray()) {
                if (s.isObject()) {
                    String kRaw = optionalString(s, "kind", "TEXT");
                    CustomBlockPart.Kind kind = "PARAM".equalsIgnoreCase(kRaw)
                            ? CustomBlockPart.Kind.PARAM
                            : CustomBlockPart.Kind.TEXT;
                    String text = optionalString(s, "text", "");
                    signatureParts.add(new CustomBlockPart(kind, text));
                }
            }
        }
        boolean hasPos = item.has("x") && item.has("y") && !item.get("x").isNull() && !item.get("y").isNull();
        double cx = hasPos ? optionalDouble(item, "x", 0.0) : 0.0;
        double cy = hasPos ? optionalDouble(item, "y", 0.0) : 0.0;
        List<BlockNode> body = parseBlockList(item.get("body"));
        return new CustomBlockDef(name, params, signatureParts, body, cx, cy, hasPos);
    }

    private static List<ThreadDef> parseThreads(JsonValue node) {
        if (node == null || node.isNull()) {
            return Collections.emptyList();
        }
        if (!node.isArray()) {
            throw new IrParseException("'threads' must be an array");
        }
        List<ThreadDef> threads = new ArrayList<ThreadDef>();
        for (JsonValue item : node.asArray()) {
            if (!item.isObject()) {
                throw new IrParseException("Thread definition must be an object");
            }
            String id = requireNonEmptyString(item, "id");
            String name = optionalString(item, "name", id);
            JsonValue onStartVal = item.get("onStart");
            if (onStartVal == null || !onStartVal.isObject()) {
                throw new IrParseException("Thread '" + id + "' is missing 'onStart' object");
            }
            OnStartConfig onStart = parseOnStart(onStartVal, id);
            List<BlockNode> body = parseBlockList(item.get("body"));
            threads.add(new ThreadDef(id, name, onStart, body));
        }
        return threads;
    }

    private static List<FloatingStackDef> parseFloatingStacks(JsonValue node) {
        if (node == null || node.isNull()) {
            return Collections.emptyList();
        }
        if (!node.isArray()) {
            throw new IrParseException("'disabledStacks' must be an array");
        }
        List<FloatingStackDef> stacks = new ArrayList<FloatingStackDef>();
        for (JsonValue item : node.asArray()) {
            if (!item.isObject()) {
                throw new IrParseException("Floating stack definition must be an object");
            }
            double x = optionalDouble(item, "x", 0.0);
            double y = optionalDouble(item, "y", 0.0);
            List<BlockNode> blocks = parseBlockList(item.get("blocks"));
            stacks.add(new FloatingStackDef(x, y, blocks));
        }
        return stacks;
    }

    private static List<FloatingExprDef> parseFloatingExprs(JsonValue node) {
        if (node == null || node.isNull()) {
            return Collections.emptyList();
        }
        if (!node.isArray()) {
            throw new IrParseException("'disabledExprs' must be an array");
        }
        List<FloatingExprDef> exprs = new ArrayList<FloatingExprDef>();
        for (JsonValue item : node.asArray()) {
            if (!item.isObject()) {
                throw new IrParseException("Floating expression definition must be an object");
            }
            double x = optionalDouble(item, "x", 0.0);
            double y = optionalDouble(item, "y", 0.0);
            ExprNode expr = requireExpr(item, "expr");
            exprs.add(new FloatingExprDef(x, y, expr));
        }
        return exprs;
    }

    private static OnStartConfig parseOnStart(JsonValue obj, String threadId) {
        TriggerType triggerType = parseEnum(
                TriggerType.class,
                requireNonEmptyString(obj, "triggerType"),
                "triggerType"
        );
        String hotkey = optionalString(obj, "hotkey", null);
        String messageName = optionalString(obj, "messageName", optionalString(obj, "message", null));
        ExprNode condition = obj.has("condition") && !obj.get("condition").isNull()
                ? parseExpr(obj.get("condition"))
                : null;

        if (triggerType == TriggerType.HOTKEY && (hotkey == null || hotkey.trim().isEmpty())) {
            throw new IrParseException("Thread '" + threadId + "' with HOTKEY trigger requires 'hotkey'");
        }
        if (triggerType == TriggerType.ON_MESSAGE && (messageName == null || messageName.trim().isEmpty())) {
            throw new IrParseException("Thread '" + threadId + "' with ON_MESSAGE trigger requires 'messageName'");
        }
        if (triggerType == TriggerType.ON_CONDITION && condition == null) {
            throw new IrParseException("Thread '" + threadId + "' with ON_CONDITION trigger requires 'condition'");
        }

        String reentryRaw = optionalString(obj, "reentryPolicy", "IGNORE");
        ReentryPolicy reentryPolicy = "PARALLEL".equalsIgnoreCase(reentryRaw.trim())
                ? ReentryPolicy.IGNORE
                : parseEnum(ReentryPolicy.class, reentryRaw, "reentryPolicy");
        int priority = optionalInt(obj, "priority", 0);
        return new OnStartConfig(triggerType, hotkey, messageName, condition, reentryPolicy, priority);
    }

    private static List<BlockNode> parseBlockList(JsonValue node) {
        if (node == null || node.isNull()) {
            return Collections.emptyList();
        }
        if (!node.isArray()) {
            throw new IrParseException("Block list must be a JSON array");
        }
        List<BlockNode> blocks = new ArrayList<BlockNode>();
        for (JsonValue item : node.asArray()) {
            blocks.add(parseBlock(item));
        }
        return blocks;
    }

    private static BlockNode parseBlock(JsonValue node) {
        if (node == null || !node.isObject()) {
            throw new IrParseException("Statement block must be a JSON object");
        }
        String id = optionalString(node, "id", "");
        BlockOp op = parseEnum(BlockOp.class, requireNonEmptyString(node, "op"), "block op");
        BlockNode.Builder b = BlockNode.builder(id, op);
        b.autoYield(optionalBoolean(node, "autoYield", true));

        switch (op) {
            case IF:
                b.condition(requireExpr(node, "condition"));
                b.doBlocks(parseBlockList(node.get("do")));
                if (node.has("else")) {
                    b.elseBlocks(parseBlockList(node.get("else")));
                } else if (node.has("elseDo")) {
                    b.elseBlocks(parseBlockList(node.get("elseDo")));
                }
                break;
            case ELSE_IF:
                b.condition(requireExpr(node, "condition"));
                b.doBlocks(parseBlockList(node.get("do")));
                break;
            case ELSE:
                b.doBlocks(parseBlockList(node.get("do")));
                break;
            case WHILE:
                b.condition(requireExpr(node, "condition"));
                b.doBlocks(parseBlockList(node.get("do")));
                break;
            case REPEAT:
                b.countExpr(requireExprOrNumber(node, "count"));
                b.doBlocks(parseBlockList(node.get("do")));
                break;
            case FOR:
                b.varName(optionalString(node, "name", optionalString(node, "var", "i")));
                b.fromExpr(requireExprOrNumber(node, "from"));
                b.toExpr(requireExprOrNumber(node, "to"));
                b.stepExpr(node.has("step")
                        ? requireExprOrNumber(node, "step")
                        : (node.has("by")
                            ? requireExprOrNumber(node, "by")
                            : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(1.0).build()));
                b.doBlocks(parseBlockList(node.get("do")));
                break;
            case WAIT_TICKS:
                b.ticksExpr(requireExprOrNumber(node, "ticks"));
                break;
            case WAIT_UNTIL:
                b.condition(requireExpr(node, "condition"));
                break;
            case BREAK:
            case CONTINUE:
            case STOP_THREAD:
            case YIELD:
            case RETURN:
                break;
            case SET_VAR:
            case CHANGE_VAR:
                b.varName(requireNonEmptyString(node, "name"));
                b.valueExpr(requireExpr(node, "value"));
                break;
            case LIST_APPEND:
                b.varName(requireNonEmptyString(node, "name"));
                b.valueExpr(requireExpr(node, "value"));
                break;
            case LIST_SET:
                b.varName(requireNonEmptyString(node, "name"));
                b.indexExpr(requireExprOrNumber(node, "index"));
                b.valueExpr(requireExpr(node, "value"));
                break;
            case LIST_REMOVE:
                b.varName(requireNonEmptyString(node, "name"));
                b.indexExpr(requireExprOrNumber(node, "index"));
                break;
            case LIST_CLEAR:
                b.varName(requireNonEmptyString(node, "name"));
                break;
            case CALL_CUSTOM:
                String customName = optionalString(node, "name", optionalString(node, "customBlock", null));
                if (customName == null || customName.trim().isEmpty()) {
                    throw new IrParseException("CALL_CUSTOM block requires 'name' or 'customBlock'");
                }
                b.customBlockName(customName);
                JsonValue argsVal = node.get("args");
                if (argsVal != null && !argsVal.isNull()) {
                    if (!argsVal.isArray()) {
                        throw new IrParseException("CALL_CUSTOM 'args' must be an array");
                    }
                    List<ExprNode> args = new ArrayList<ExprNode>();
                    for (JsonValue arg : argsVal.asArray()) {
                        args.add(parseExprOrLiteral(arg));
                    }
                    b.args(args);
                }
                break;
            case BROADCAST:
                b.message(requireNonEmptyString(node, "message"));
                break;
            case KEY_HOLD:
                b.logicalKey(parseLogicalKey(requireNonEmptyString(node, "key")));
                if (node.has("ticks")) {
                    b.ticksExpr(requireExprOrNumber(node, "ticks"));
                } else {
                    b.ticksExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(1.0).build());
                }
                break;
            case KEY_PRESS:
                b.logicalKey(parseLogicalKey(requireNonEmptyString(node, "key")));
                break;
            case SELECT_ITEM:
                b.itemIdExpr(requireExprOrString(node, "itemId"));
                break;
            case SELECT_SLOT:
                b.slotExpr(requireExprOrNumber(node, "slot"));
                break;
            case SMOOTH_LOOK:
                b.yawExpr(requireExprOrNumber(node, "yaw"));
                b.pitchExpr(requireExprOrNumber(node, "pitch"));
                if (node.has("durationTicks")) {
                    b.durationTicksExpr(requireExprOrNumber(node, "durationTicks"));
                } else {
                    b.durationTicksExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(1.0).build());
                }
                break;
            case LOG:
                b.valueExpr(requireExprOrString(node, "message"));
                String levelRaw = optionalString(node, "level", "INFO");
                b.logLevel(parseEnum(LogLevel.class, levelRaw, "log level"));
                break;
            case DISPLAY:
                b.valueExpr(node.has("value")
                        ? requireExprOrString(node, "value")
                        : ExprNode.builder(ExprOp.CONST_STRING).stringValue("").build());
                break;
            case SEND_CHAT:
                b.valueExpr(requireExprOrString(node, "message"));
                break;
            case RUN_COMMAND:
                b.valueExpr(requireExprOrString(node, "command"));
                break;
            case DROP_ITEM:
                if (node.has("itemId") && !node.get("itemId").isNull()) {
                    b.itemIdExpr(requireExprOrString(node, "itemId"));
                }
                break;
            case KEY_ACTION:
                b.logicalKey(parseLogicalKey(optionalString(node, "key", LogicalKey.FORWARD.name())));
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case RAW_KEY:
                b.keyCombo(optionalString(node, "combo", "W"));
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case MOUSE_ACTION:
                b.actionTarget(optionalString(node, "button", ActionCatalog.defaultSecondaryKey(op)));
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case MOUSE_MOVE:
                b.yawExpr(node.has("x") ? requireExprOrNumber(node, "x")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build());
                b.pitchExpr(node.has("y") ? requireExprOrNumber(node, "y")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build());
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case LOOK_ACTION:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                b.yawExpr(node.has("yaw") ? requireExprOrNumber(node, "yaw")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build());
                b.pitchExpr(node.has("pitch") ? requireExprOrNumber(node, "pitch")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build());
                b.durationTicksExpr(node.has("durationTicks") ? requireExprOrNumber(node, "durationTicks")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(10.0).build());
                break;
            case LOOK_AT:
                b.targetPosExpr(node.has("pos") ? requireExpr(node, "pos")
                        : ExprNode.builder(ExprOp.CONST_VEC3)
                                .xExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .yExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .zExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .build());
                b.durationTicksExpr(node.has("durationTicks") ? requireExprOrNumber(node, "durationTicks")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(10.0).build());
                break;
            case CAMERA_VIEW:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case MOVE_SLOT:
                b.actionTarget(optionalString(node, "fromRegion", "PLAYER"));
                b.slotExpr(node.has("fromSlot") ? requireExprOrNumber(node, "fromSlot")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build());
                b.secondaryTarget(optionalString(node, "toRegion", "PLAYER"));
                b.toSlotExpr(node.has("toSlot") ? requireExprOrNumber(node, "toSlot")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(9.0).build());
                b.countExpr(node.has("count") ? requireExprOrNumber(node, "count")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(-1.0).build());
                break;
            case QUICK_MOVE_SLOT:
                b.actionTarget(optionalString(node, "region", "CONTAINER"));
                b.slotExpr(node.has("slot") ? requireExprOrNumber(node, "slot")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build());
                break;
            case HAND_ACTION:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case INTERACT_BLOCK:
                b.actionTarget(optionalString(node, "action", ActionCatalog.defaultSecondaryKey(op)));
                b.targetPosExpr(node.has("pos") ? requireExpr(node, "pos")
                        : ExprNode.builder(ExprOp.CONST_VEC3)
                                .xExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .yExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .zExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .build());
                b.actionMode(optionalString(node, "face", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case INTERACT_ENTITY:
                b.actionTarget(optionalString(node, "category", ActionCatalog.defaultSecondaryKey(op)));
                b.rangeExpr(node.has("radius") ? requireExprOrNumber(node, "radius")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(4.5).build());
                b.actionMode(optionalString(node, "action", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case CHAT_ACTION:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                b.valueExpr(node.has("text") ? requireExprOrString(node, "text")
                        : ExprNode.builder(ExprOp.CONST_STRING).stringValue("hello").build());
                break;
            case SESSION_ACTION:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case NOTIFY_ACTION:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                b.valueExpr(node.has("text") ? requireExprOrString(node, "text")
                        : ExprNode.builder(ExprOp.CONST_STRING).stringValue("hello").build());
                break;
            case PLAY_SOUND:
                b.actionMode(optionalString(node, "sound", ActionCatalog.defaultPrimaryKey(op)));
                b.volumeExpr(node.has("volume") ? requireExprOrNumber(node, "volume")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(1.0).build());
                b.pitchExpr(node.has("pitch") ? requireExprOrNumber(node, "pitch")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(1.0).build());
                break;
            case CLIENT_ACTION:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case BARITONE_GOTO:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                b.targetPosExpr(node.has("pos") ? requireExpr(node, "pos")
                        : ExprNode.builder(ExprOp.CONST_VEC3)
                                .xExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .yExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .zExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .build());
                break;
            case BARITONE_MINE: {
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                List<ExprNode> targets = new ArrayList<ExprNode>();
                if (node.has("blockIds") && node.get("blockIds").isArray()) {
                    for (JsonValue el : node.get("blockIds").asArray()) {
                        targets.add(parseExprOrLiteral(el));
                    }
                }
                if (targets.isEmpty()) {
                    ExprNode single = node.has("blockId") ? requireExprOrString(node, "blockId")
                            : ExprNode.builder(ExprOp.CONST_STRING).stringValue("minecraft:diamond_ore").build();
                    targets.add(single);
                }
                b.args(targets);
                b.itemIdExpr(targets.get(0));
                b.countExpr(node.has("count") ? requireExprOrNumber(node, "count")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(-1.0).build());
                break;
            }
            case BARITONE_TASK:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                break;
            case BARITONE_FOLLOW:
                b.actionMode(optionalString(node, "mode", ActionCatalog.defaultPrimaryKey(op)));
                b.valueExpr(node.has("target") ? requireExprOrString(node, "target")
                        : ExprNode.builder(ExprOp.CONST_STRING).stringValue("").build());
                break;
            default:
                throw new IrParseException("Unhandled BlockOp: " + op);
        }
        return b.build();
    }

    private static ExprNode parseExpr(JsonValue node) {
        if (node == null || !node.isObject()) {
            throw new IrParseException("Expression node must be a JSON object");
        }
        ExprOp op = parseEnum(ExprOp.class, requireNonEmptyString(node, "op"), "expr op");
        ExprNode.Builder b = ExprNode.builder(op);
        switch (op) {
            case CONST_NUMBER:
                b.numberValue(requireDouble(node, "value"));
                break;
            case CONST_BOOL:
                b.booleanValue(requireBoolean(node, "value"));
                break;
            case CONST_STRING:
                b.stringValue(requireString(node, "value"));
                break;
            case CONST_VEC3:
                b.xExpr(requireExprOrNumber(node, "x"));
                b.yExpr(requireExprOrNumber(node, "y"));
                b.zExpr(requireExprOrNumber(node, "z"));
                break;
            case GET_VAR:
                b.name(requireNonEmptyString(node, "name"));
                break;
            case LIST_GET:
                b.name(requireNonEmptyString(node, "name"));
                b.indexExpr(requireExprOrNumber(node, "index"));
                break;
            case LIST_LENGTH:
                b.name(requireNonEmptyString(node, "name"));
                break;
            case CONCAT:
                if (node.has("parts") && node.get("parts").isArray()) {
                    List<ExprNode> parts = new ArrayList<ExprNode>();
                    for (JsonValue el : node.get("parts").asArray()) {
                        parts.add(parseExprOrLiteral(el));
                    }
                    b.parts(parts);
                    if (parts.size() >= 1) {
                        b.left(parts.get(0));
                    }
                    if (parts.size() >= 2) {
                        b.right(parts.get(1));
                    }
                } else {
                    ExprNode l = requireExpr(node, "left");
                    ExprNode r = requireExpr(node, "right");
                    b.left(l).right(r).parts(java.util.Arrays.asList(l, r));
                }
                break;
            case ADD:
            case SUB:
            case MUL:
            case DIV:
            case MOD:
            case POW:
            case MIN:
            case MAX:
            case RANDOM_RANGE:
            case VEC3_ADD:
            case VEC3_SUB:
            case VEC3_SCALE:
            case VEC3_DISTANCE:
            case EQ:
            case NEQ:
            case LT:
            case LTE:
            case GT:
            case GTE:
            case AND:
            case OR:
            case XOR:
                b.left(requireExpr(node, "left"));
                b.right(requireExpr(node, "right"));
                break;
            case NEG:
            case ABS:
            case FLOOR:
            case CEIL:
            case ROUND:
            case SQRT:
            case STR_LENGTH:
            case VEC3_X:
            case VEC3_Y:
            case VEC3_Z:
            case VEC3_LENGTH:
            case NOT:
                b.left(requireExprOrLeftOrValue(node));
                break;
            case MATH_UNARY:
                b.infoProp(optionalString(node, "prop", "ABS"));
                if (node.has("left") && !node.get("left").isNull()) {
                    b.left(parseExprOrLiteral(node.get("left")));
                } else if (node.has("value") && !node.get("value").isNull()) {
                    b.left(parseExprOrLiteral(node.get("value")));
                } else {
                    b.left(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build());
                }
                break;
            case VEC3_UNARY:
                b.infoProp(optionalString(node, "prop", "LENGTH"));
                if (node.has("left") && !node.get("left").isNull()) {
                    b.left(parseExprOrLiteral(node.get("left")));
                } else if (node.has("value") && !node.get("value").isNull()) {
                    b.left(parseExprOrLiteral(node.get("value")));
                }
                break;
            case VEC3_BINARY:
                b.infoProp(optionalString(node, "prop", "DOT"));
                if (node.has("left") && !node.get("left").isNull()) {
                    b.left(parseExprOrLiteral(node.get("left")));
                }
                if (node.has("right") && !node.get("right").isNull()) {
                    b.right(parseExprOrLiteral(node.get("right")));
                }
                break;
            case FIND_HOTBAR_SLOT:
            case FIND_INVENTORY_SLOT:
                b.itemIdExpr(requireExprOrString(node, "itemId"));
                break;
            case GET_TARGETED_BLOCK:
                if (node.has("maxDistance")) {
                    b.maxDistanceExpr(requireExprOrNumber(node, "maxDistance"));
                } else {
                    b.maxDistanceExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(5.0).build());
                }
                break;
            case IS_KEY_DOWN:
                if (node.has("combo")) {
                    b.keyCombo(optionalString(node, "combo", "W"));
                } else if (node.has("key")) {
                    String rawKey = requireNonEmptyString(node, "key");
                    try {
                        b.logicalKey(LogicalKey.fromString(rawKey));
                    } catch (IllegalArgumentException ignored) {
                        b.keyCombo(rawKey);
                    }
                } else {
                    b.keyCombo("W");
                }
                break;
            case GET_PLAYER_POS:
            case GET_PLAYER_YAW:
            case GET_PLAYER_PITCH:
            case GET_PLAYER_HEALTH:
            case GET_PLAYER_HUNGER:
            case IS_GUI_OPEN:
            case IS_WINDOW_FOCUSED:
                break;
            case INFO_PLAYER:
            case INFO_NAV:
            case INFO_PLAYER_STATE:
            case INFO_HAND:
            case INFO_WORLD:
            case INFO_CLIENT_STATE:
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                break;
            case INFO_EFFECT:
                b.itemIdExpr(node.has("effectId") ? requireExprOrString(node, "effectId")
                        : ExprNode.builder(ExprOp.CONST_STRING).stringValue("minecraft:speed").build());
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                break;
            case INFO_HAS_EFFECT:
                b.itemIdExpr(node.has("effectId") ? requireExprOrString(node, "effectId")
                        : ExprNode.builder(ExprOp.CONST_STRING).stringValue("minecraft:poison").build());
                break;
            case INFO_ARMOR:
                b.infoTarget(optionalString(node, "target", InfoCatalog.defaultSecondaryKey(op)));
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                break;
            case INFO_SLOT:
                b.infoTarget(optionalString(node, "target", InfoCatalog.defaultSecondaryKey(op)));
                b.indexExpr(node.has("slot") ? requireExprOrNumber(node, "slot")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build());
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                break;
            case INFO_ITEM:
                b.itemIdExpr(node.has("itemId") ? requireExprOrString(node, "itemId")
                        : ExprNode.builder(ExprOp.CONST_STRING).stringValue("minecraft:torch").build());
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                break;
            case INFO_TARGET:
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                b.maxDistanceExpr(node.has("maxDistance") ? requireExprOrNumber(node, "maxDistance")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(5.0).build());
                break;
            case INFO_BLOCK_AT:
            case INFO_BLOCK_STATE:
                b.left(node.has("pos") ? requireExpr(node, "pos")
                        : ExprNode.builder(ExprOp.CONST_VEC3)
                                .xExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .yExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .zExpr(ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build())
                                .build());
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                break;
            case INFO_FIND_BLOCK:
                b.itemIdExpr(node.has("blockId") ? requireExprOrString(node, "blockId")
                        : ExprNode.builder(ExprOp.CONST_STRING).stringValue("minecraft:diamond_ore").build());
                b.maxDistanceExpr(node.has("radius") ? requireExprOrNumber(node, "radius")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(16.0).build());
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                break;
            case INFO_NEAREST_ENTITY:
            case INFO_NEAREST_ENTITY_STATE:
                b.infoTarget(optionalString(node, "target", InfoCatalog.defaultSecondaryKey(op)));
                b.maxDistanceExpr(node.has("radius") ? requireExprOrNumber(node, "radius")
                        : ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(32.0).build());
                b.infoProp(optionalString(node, "prop", InfoCatalog.defaultPrimaryKey(op)));
                break;
            case INFO_BARITONE_RUNNING:
                break;
            default:
                throw new IrParseException("Unhandled ExprOp: " + op);
        }
        return b.build();
    }

    private static ExprNode requireExprOrLeftOrValue(JsonValue obj) {
        if (obj.has("value")) {
            return parseExprOrLiteral(obj.get("value"));
        }
        if (obj.has("left")) {
            return parseExprOrLiteral(obj.get("left"));
        }
        throw new IrParseException("Unary expression requires 'value' or 'left'");
    }

    private static ExprNode requireExpr(JsonValue obj, String field) {
        JsonValue val = obj.get(field);
        if (val == null || val.isNull()) {
            throw new IrParseException("Missing required expression field '" + field + "'");
        }
        return parseExprOrLiteral(val);
    }

    private static ExprNode requireExprOrNumber(JsonValue obj, String field) {
        JsonValue val = obj.get(field);
        if (val == null || val.isNull()) {
            throw new IrParseException("Missing required field '" + field + "'");
        }
        if (val.isNumber()) {
            return ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(val.asDouble()).build();
        }
        if (val.isObject()) {
            return parseExpr(val);
        }
        throw new IrParseException("Field '" + field + "' must be a number or expression object");
    }

    private static ExprNode requireExprOrString(JsonValue obj, String field) {
        JsonValue val = obj.get(field);
        if (val == null || val.isNull()) {
            throw new IrParseException("Missing required field '" + field + "'");
        }
        if (val.isString()) {
            return ExprNode.builder(ExprOp.CONST_STRING).stringValue(val.asString()).build();
        }
        if (val.isObject()) {
            return parseExpr(val);
        }
        throw new IrParseException("Field '" + field + "' must be a string or expression object");
    }

    private static ExprNode parseExprOrLiteral(JsonValue val) {
        if (val == null || val.isNull()) {
            return ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(0.0).build();
        }
        switch (val.getKind()) {
            case OBJECT:
                return parseExpr(val);
            case NUMBER:
                return ExprNode.builder(ExprOp.CONST_NUMBER).numberValue(val.asDouble()).build();
            case BOOLEAN:
                return ExprNode.builder(ExprOp.CONST_BOOL).booleanValue(val.asBoolean()).build();
            case STRING:
                return ExprNode.builder(ExprOp.CONST_STRING).stringValue(val.asString()).build();
            default:
                throw new IrParseException("Unsupported literal in expression: " + val.getKind());
        }
    }

    private static LogicalKey parseLogicalKey(String raw) {
        try {
            return LogicalKey.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw new IrParseException(e.getMessage(), e);
        }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> enumType, String raw, String label) {
        try {
            return Enum.valueOf(enumType, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IrParseException("Invalid " + label + ": '" + raw + "'", e);
        }
    }

    private static int requireInt(JsonValue obj, String field) {
        JsonValue val = obj.get(field);
        if (val == null || !val.isNumber()) {
            throw new IrParseException("Missing or non-numeric field '" + field + "'");
        }
        return val.asInt();
    }

    private static int optionalInt(JsonValue obj, String field, int defaultVal) {
        JsonValue val = obj.get(field);
        if (val == null || val.isNull()) {
            return defaultVal;
        }
        if (!val.isNumber()) {
            throw new IrParseException("Field '" + field + "' must be a number");
        }
        return val.asInt();
    }

    private static double requireDouble(JsonValue obj, String field) {
        JsonValue val = obj.get(field);
        if (val == null || !val.isNumber()) {
            throw new IrParseException("Missing or non-numeric field '" + field + "'");
        }
        return val.asDouble();
    }

    private static double optionalDouble(JsonValue obj, String field, double defaultVal) {
        JsonValue val = obj.get(field);
        if (val == null || val.isNull()) {
            return defaultVal;
        }
        if (!val.isNumber()) {
            throw new IrParseException("Field '" + field + "' must be a number");
        }
        return val.asDouble();
    }

    private static boolean requireBoolean(JsonValue obj, String field) {
        JsonValue val = obj.get(field);
        if (val == null || !val.isBoolean()) {
            throw new IrParseException("Missing or non-boolean field '" + field + "'");
        }
        return val.asBoolean();
    }

    private static boolean optionalBoolean(JsonValue obj, String field, boolean defaultVal) {
        JsonValue val = obj.get(field);
        if (val == null || val.isNull()) {
            return defaultVal;
        }
        if (!val.isBoolean()) {
            throw new IrParseException("Field '" + field + "' must be a boolean");
        }
        return val.asBoolean();
    }

    private static String requireString(JsonValue obj, String field) {
        JsonValue val = obj.get(field);
        if (val == null || !val.isString()) {
            throw new IrParseException("Missing or non-string field '" + field + "'");
        }
        return val.asString();
    }

    private static String requireNonEmptyString(JsonValue obj, String field) {
        String s = requireString(obj, field);
        if (s.trim().isEmpty()) {
            throw new IrParseException("Field '" + field + "' cannot be empty");
        }
        return s;
    }

    private static String optionalString(JsonValue obj, String field, String defaultVal) {
        JsonValue val = obj.get(field);
        if (val == null || val.isNull()) {
            return defaultVal;
        }
        if (!val.isString()) {
            throw new IrParseException("Field '" + field + "' must be a string");
        }
        return val.asString();
    }
}
