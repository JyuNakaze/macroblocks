package com.macroblocks.core.ir;

import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.json.JsonWriter;
import com.macroblocks.core.value.MacroList;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;

import java.util.List;

/**
 * Serializes ScriptIr ASTs back into indented Script IR v1 JSON.
 */
public final class IrSerializer {
    private IrSerializer() {
    }

    public static String serialize(ScriptIr script) {
        if (script == null) {
            throw new IllegalArgumentException("ScriptIr cannot be null");
        }
        JsonWriter w = new JsonWriter();
        w.beginObject();
        w.key("schemaVersion", true).writeInt(script.getSchemaVersion());
        w.key("mcVersion", false).writeString(script.getMcVersion() == null ? "" : script.getMcVersion());
        w.key("scriptName", false).writeString(script.getScriptName());

        w.key("variables", false);
        writeVariables(w, script.getVariables());

        w.key("customBlocks", false);
        writeCustomBlocks(w, script.getCustomBlocks());

        w.key("threads", false);
        writeThreads(w, script.getThreads());

        List<FloatingStackDef> disabledStacks = script.getDisabledStacks();
        if (!disabledStacks.isEmpty()) {
            w.key("disabledStacks", false);
            writeFloatingStacks(w, disabledStacks);
        }

        List<FloatingExprDef> disabledExprs = script.getDisabledExprs();
        if (!disabledExprs.isEmpty()) {
            w.key("disabledExprs", false);
            writeFloatingExprs(w, disabledExprs);
        }

        w.endObject(true);
        return w.toString() + "\n";
    }

    private static void writeVariables(JsonWriter w, List<VariableDef> variables) {
        w.beginArray();
        for (int i = 0; i < variables.size(); i++) {
            VariableDef v = variables.get(i);
            w.arrayElement(i == 0).beginObject();
            w.key("name", true).writeString(v.getName());
            w.key("type", false).writeString(v.getType().name());
            if (v.getType() == ValueType.LIST) {
                MacroList list = v.getInitialValue().asList();
                if (list.getMaxCapacity() != MacroList.DEFAULT_MAX_CAPACITY) {
                    w.key("maxCapacity", false).writeInt(list.getMaxCapacity());
                }
            }
            w.key("initialValue", false);
            writeMacroValue(w, v.getInitialValue());
            w.endObject(true);
        }
        w.endArray(!variables.isEmpty());
    }

    private static void writeMacroValue(JsonWriter w, MacroValue val) {
        if (val == null) {
            w.writeNumber(0.0);
            return;
        }
        switch (val.getType()) {
            case NUMBER:
                w.writeNumber(val.asNumber());
                break;
            case BOOLEAN:
                w.writeBoolean(val.asBoolean());
                break;
            case STRING:
                w.writeString(val.asString());
                break;
            case VECTOR3: {
                Vec3d vec = val.asVector3();
                w.beginObject();
                w.key("x", true).writeNumber(vec.x);
                w.key("y", false).writeNumber(vec.y);
                w.key("z", false).writeNumber(vec.z);
                w.endObject(true);
                break;
            }
            case LIST: {
                List<MacroValue> items = val.asList().snapshot();
                w.beginArray();
                for (int i = 0; i < items.size(); i++) {
                    w.arrayElement(i == 0);
                    writeMacroValue(w, items.get(i));
                }
                w.endArray(!items.isEmpty());
                break;
            }
            default:
                w.writeNumber(0.0);
                break;
        }
    }

    private static void writeCustomBlocks(JsonWriter w, List<CustomBlockDef> blocks) {
        w.beginArray();
        for (int i = 0; i < blocks.size(); i++) {
            w.arrayElement(i == 0);
            writeCustomBlockDef(w, blocks.get(i));
        }
        w.endArray(!blocks.isEmpty());
    }

    static void writeCustomBlockDef(JsonWriter w, CustomBlockDef def) {
        w.beginObject();
        w.key("name", true).writeString(def.getName());
        w.key("params", false).beginArray();
        List<CustomBlockParam> params = def.getParams();
        for (int p = 0; p < params.size(); p++) {
            CustomBlockParam param = params.get(p);
            w.arrayElement(p == 0).beginObject();
            w.key("name", true).writeString(param.getName());
            w.key("type", false).writeString(param.getType().name());
            w.endObject(true);
        }
        w.endArray(!params.isEmpty());
        List<CustomBlockPart> signature = def.getSignatureParts();
        if (signature != null && !signature.isEmpty()) {
            w.key("signature", false).beginArray();
            for (int s = 0; s < signature.size(); s++) {
                CustomBlockPart part = signature.get(s);
                w.arrayElement(s == 0).beginObject();
                w.key("kind", true).writeString(part.getKind().name());
                w.key("text", false).writeString(part.getText());
                w.endObject(true);
            }
            w.endArray(true);
        }
        if (def.hasCanvasPos()) {
            w.key("x", false).writeNumber(def.getCanvasX());
            w.key("y", false).writeNumber(def.getCanvasY());
        }
        w.key("body", false);
        writeBlockList(w, def.getBody());
        w.endObject(true);
    }

    private static void writeThreads(JsonWriter w, List<ThreadDef> threads) {
        w.beginArray();
        for (int i = 0; i < threads.size(); i++) {
            ThreadDef t = threads.get(i);
            w.arrayElement(i == 0).beginObject();
            w.key("id", true).writeString(t.getId());
            w.key("name", false).writeString(t.getName());
            w.key("onStart", false);
            writeOnStart(w, t.getOnStart());
            w.key("body", false);
            writeBlockList(w, t.getBody());
            w.endObject(true);
        }
        w.endArray(!threads.isEmpty());
    }

    private static void writeFloatingStacks(JsonWriter w, List<FloatingStackDef> stacks) {
        w.beginArray();
        for (int i = 0; i < stacks.size(); i++) {
            FloatingStackDef stack = stacks.get(i);
            w.arrayElement(i == 0).beginObject();
            w.key("x", true).writeNumber(stack.getX());
            w.key("y", false).writeNumber(stack.getY());
            w.key("blocks", false);
            writeBlockList(w, stack.getBlocks());
            w.endObject(true);
        }
        w.endArray(!stacks.isEmpty());
    }

    private static void writeFloatingExprs(JsonWriter w, List<FloatingExprDef> exprs) {
        w.beginArray();
        for (int i = 0; i < exprs.size(); i++) {
            FloatingExprDef fe = exprs.get(i);
            w.arrayElement(i == 0).beginObject();
            w.key("x", true).writeNumber(fe.getX());
            w.key("y", false).writeNumber(fe.getY());
            w.key("expr", false);
            writeExpr(w, fe.getExpr());
            w.endObject(true);
        }
        w.endArray(!exprs.isEmpty());
    }

    private static void writeOnStart(JsonWriter w, OnStartConfig onStart) {
        w.beginObject();
        w.key("triggerType", true).writeString(onStart.getTriggerType().name());
        if (onStart.getHotkey() != null) {
            w.key("hotkey", false).writeString(onStart.getHotkey());
        }
        if (onStart.getMessageName() != null) {
            w.key("messageName", false).writeString(onStart.getMessageName());
        }
        if (onStart.getCondition() != null) {
            w.key("condition", false);
            writeExpr(w, onStart.getCondition());
        }
        w.key("reentryPolicy", false).writeString(onStart.getReentryPolicy().name());
        w.key("priority", false).writeInt(onStart.getPriority());
        w.endObject(true);
    }

    private static void writeBlockList(JsonWriter w, List<BlockNode> blocks) {
        w.beginArray();
        for (int i = 0; i < blocks.size(); i++) {
            w.arrayElement(i == 0);
            writeBlock(w, blocks.get(i));
        }
        w.endArray(!blocks.isEmpty());
    }

    private static void writeBlock(JsonWriter w, BlockNode block) {
        w.beginObject();
        w.key("id", true).writeString(block.getId() == null ? "" : block.getId());
        w.key("op", false).writeString(block.getOp().name());

        switch (block.getOp()) {
            case IF:
                w.key("condition", false);
                writeBoolExpr(w, block.getCondition());
                w.key("do", false);
                writeBlockList(w, block.getDoBlocks());
                if (!block.getElseBlocks().isEmpty()) {
                    w.key("else", false);
                    writeBlockList(w, block.getElseBlocks());
                }
                break;
            case ELSE_IF:
                w.key("condition", false);
                writeBoolExpr(w, block.getCondition());
                w.key("do", false);
                writeBlockList(w, block.getDoBlocks());
                break;
            case ELSE:
                w.key("do", false);
                writeBlockList(w, block.getDoBlocks());
                break;
            case WHILE:
                w.key("autoYield", false).writeBoolean(block.isAutoYield());
                w.key("condition", false);
                writeBoolExpr(w, block.getCondition());
                w.key("do", false);
                writeBlockList(w, block.getDoBlocks());
                break;
            case REPEAT:
                w.key("autoYield", false).writeBoolean(block.isAutoYield());
                w.key("count", false);
                writeExpr(w, block.getCountExpr());
                w.key("do", false);
                writeBlockList(w, block.getDoBlocks());
                break;
            case FOR:
                w.key("autoYield", false).writeBoolean(block.isAutoYield());
                w.key("name", false).writeString(
                        block.getVarName() == null || block.getVarName().trim().isEmpty() ? "i" : block.getVarName());
                w.key("from", false);
                writeExpr(w, block.getFromExpr());
                w.key("to", false);
                writeExpr(w, block.getToExpr());
                w.key("step", false);
                writeExpr(w, block.getStepExpr());
                w.key("do", false);
                writeBlockList(w, block.getDoBlocks());
                break;
            case WAIT_TICKS:
                w.key("ticks", false);
                writeExpr(w, block.getTicksExpr());
                break;
            case WAIT_UNTIL:
                w.key("autoYield", false).writeBoolean(block.isAutoYield());
                w.key("condition", false);
                writeBoolExpr(w, block.getCondition());
                break;
            case BREAK:
            case CONTINUE:
            case STOP_THREAD:
            case YIELD:
            case RETURN:
                break;
            case SET_VAR:
            case CHANGE_VAR:
            case LIST_APPEND:
                w.key("name", false).writeString(block.getVarName());
                w.key("value", false);
                writeExpr(w, block.getValueExpr());
                break;
            case LIST_SET:
                w.key("name", false).writeString(block.getVarName());
                w.key("index", false);
                writeExpr(w, block.getIndexExpr());
                w.key("value", false);
                writeExpr(w, block.getValueExpr());
                break;
            case LIST_REMOVE:
                w.key("name", false).writeString(block.getVarName());
                w.key("index", false);
                writeExpr(w, block.getIndexExpr());
                break;
            case LIST_CLEAR:
                w.key("name", false).writeString(block.getVarName());
                break;
            case CALL_CUSTOM:
                w.key("name", false).writeString(block.getCustomBlockName());
                w.key("args", false).beginArray();
                List<ExprNode> args = block.getArgs();
                for (int i = 0; i < args.size(); i++) {
                    w.arrayElement(i == 0);
                    writeExpr(w, args.get(i));
                }
                w.endArray(!args.isEmpty());
                break;
            case BROADCAST:
                w.key("message", false).writeString(block.getMessage());
                break;
            case KEY_HOLD:
                w.key("key", false).writeString(block.getLogicalKey().name());
                w.key("ticks", false);
                writeExpr(w, block.getTicksExpr());
                break;
            case KEY_PRESS:
                w.key("key", false).writeString(block.getLogicalKey().name());
                break;
            case SELECT_ITEM:
                w.key("itemId", false);
                writeExpr(w, block.getItemIdExpr());
                break;
            case SELECT_SLOT:
                w.key("slot", false);
                writeExpr(w, block.getSlotExpr());
                break;
            case SMOOTH_LOOK:
                w.key("yaw", false);
                writeExpr(w, block.getYawExpr());
                w.key("pitch", false);
                writeExpr(w, block.getPitchExpr());
                w.key("durationTicks", false);
                writeExpr(w, block.getDurationTicksExpr());
                break;
            case LOG:
                w.key("message", false);
                writeExpr(w, block.getValueExpr());
                w.key("level", false).writeString(block.getLogLevel().name());
                break;
            case DISPLAY:
                w.key("value", false);
                writeExpr(w, block.getValueExpr());
                break;
            case SEND_CHAT:
                w.key("message", false);
                writeExpr(w, block.getValueExpr());
                break;
            case RUN_COMMAND:
                w.key("command", false);
                writeExpr(w, block.getValueExpr());
                break;
            case DROP_ITEM:
                if (block.getItemIdExpr() != null) {
                    w.key("itemId", false);
                    writeExpr(w, block.getItemIdExpr());
                }
                break;
            case KEY_ACTION:
                w.key("key", false).writeString(block.getLogicalKey() == null
                        ? LogicalKey.FORWARD.name() : block.getLogicalKey().name());
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case RAW_KEY:
                w.key("combo", false).writeString(block.getKeyCombo() == null ? "W" : block.getKeyCombo());
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case MOUSE_ACTION:
                w.key("button", false).writeString(block.getActionTarget() == null
                        ? ActionCatalog.defaultSecondaryKey(block.getOp()) : block.getActionTarget());
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case MOUSE_MOVE:
                w.key("x", false);
                writeExpr(w, block.getYawExpr());
                w.key("y", false);
                writeExpr(w, block.getPitchExpr());
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case LOOK_ACTION:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                w.key("yaw", false);
                writeExpr(w, block.getYawExpr());
                w.key("pitch", false);
                writeExpr(w, block.getPitchExpr());
                w.key("durationTicks", false);
                writeExpr(w, block.getDurationTicksExpr());
                break;
            case LOOK_AT:
                w.key("pos", false);
                writeExpr(w, block.getTargetPosExpr());
                w.key("durationTicks", false);
                writeExpr(w, block.getDurationTicksExpr());
                break;
            case CAMERA_VIEW:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case MOVE_SLOT:
                w.key("fromRegion", false).writeString(block.getActionTarget() == null ? "PLAYER" : block.getActionTarget());
                w.key("fromSlot", false);
                writeExpr(w, block.getSlotExpr());
                w.key("toRegion", false).writeString(block.getSecondaryTarget() == null ? "PLAYER" : block.getSecondaryTarget());
                w.key("toSlot", false);
                writeExpr(w, block.getToSlotExpr());
                w.key("count", false);
                writeExpr(w, block.getCountExpr());
                break;
            case QUICK_MOVE_SLOT:
                w.key("region", false).writeString(block.getActionTarget() == null ? "CONTAINER" : block.getActionTarget());
                w.key("slot", false);
                writeExpr(w, block.getSlotExpr());
                break;
            case HAND_ACTION:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case INTERACT_BLOCK:
                w.key("action", false).writeString(block.getActionTarget() == null
                        ? ActionCatalog.defaultSecondaryKey(block.getOp()) : block.getActionTarget());
                w.key("pos", false);
                writeExpr(w, block.getTargetPosExpr());
                w.key("face", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case INTERACT_ENTITY:
                w.key("category", false).writeString(block.getActionTarget() == null
                        ? ActionCatalog.defaultSecondaryKey(block.getOp()) : block.getActionTarget());
                w.key("radius", false);
                writeExpr(w, block.getRangeExpr());
                w.key("action", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case CHAT_ACTION:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                w.key("text", false);
                writeExpr(w, block.getValueExpr());
                break;
            case SESSION_ACTION:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case NOTIFY_ACTION:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                w.key("text", false);
                writeExpr(w, block.getValueExpr());
                break;
            case PLAY_SOUND:
                w.key("sound", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                w.key("volume", false);
                writeExpr(w, block.getVolumeExpr());
                w.key("pitch", false);
                writeExpr(w, block.getPitchExpr());
                break;
            case CLIENT_ACTION:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case BARITONE_GOTO:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                w.key("pos", false);
                writeExpr(w, block.getTargetPosExpr());
                break;
            case BARITONE_MINE: {
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                List<ExprNode> targets = !block.getArgs().isEmpty()
                        ? block.getArgs()
                        : (block.getItemIdExpr() != null
                            ? java.util.Collections.singletonList(block.getItemIdExpr())
                            : java.util.Collections.<ExprNode>emptyList());
                w.key("blockId", false);
                writeExpr(w, targets.isEmpty() ? null : targets.get(0));
                if (targets.size() > 1) {
                    w.key("blockIds", false).beginArray();
                    for (int i = 0; i < targets.size(); i++) {
                        w.arrayElement(i == 0);
                        writeExpr(w, targets.get(i));
                    }
                    w.endArray(true);
                }
                w.key("count", false);
                writeExpr(w, block.getCountExpr());
                break;
            }
            case BARITONE_TASK:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                break;
            case BARITONE_FOLLOW:
                w.key("mode", false).writeString(block.getActionMode() == null
                        ? ActionCatalog.defaultPrimaryKey(block.getOp()) : block.getActionMode());
                w.key("target", false);
                writeExpr(w, block.getValueExpr());
                break;
            default:
                break;
        }
        w.endObject(true);
    }

    private static void writeBoolExpr(JsonWriter w, ExprNode expr) {
        if (expr == null) {
            w.beginObject().key("op", true).writeString(ExprOp.CONST_BOOL.name())
                    .key("value", false).writeBoolean(false).endObject(true);
            return;
        }
        writeExpr(w, expr);
    }

    private static void writeExpr(JsonWriter w, ExprNode expr) {
        if (expr == null) {
            w.beginObject().key("op", true).writeString(ExprOp.CONST_NUMBER.name())
                    .key("value", false).writeNumber(0.0).endObject(true);
            return;
        }
        w.beginObject();
        w.key("op", true).writeString(expr.getOp().name());
        switch (expr.getOp()) {
            case CONST_NUMBER:
                w.key("value", false).writeNumber(expr.getNumberValue());
                break;
            case CONST_BOOL:
                w.key("value", false).writeBoolean(expr.getBooleanValue());
                break;
            case CONST_STRING:
                w.key("value", false).writeString(expr.getStringValue());
                break;
            case CONST_VEC3:
                w.key("x", false);
                writeExpr(w, expr.getXExpr());
                w.key("y", false);
                writeExpr(w, expr.getYExpr());
                w.key("z", false);
                writeExpr(w, expr.getZExpr());
                break;
            case GET_VAR:
            case LIST_LENGTH:
                w.key("name", false).writeString(expr.getName());
                break;
            case LIST_GET:
                w.key("name", false).writeString(expr.getName());
                w.key("index", false);
                writeExpr(w, expr.getIndexExpr());
                break;
            case CONCAT: {
                List<ExprNode> parts = expr.getParts();
                if (parts != null && !parts.isEmpty()) {
                    w.key("parts", false).beginArray();
                    for (int i = 0; i < parts.size(); i++) {
                        w.arrayElement(i == 0);
                        ExprNode part = parts.get(i);
                        if (part == null) {
                            w.beginObject().key("op", true).writeString(ExprOp.CONST_STRING.name())
                                    .key("value", false).writeString("").endObject(true);
                        } else {
                            writeExpr(w, part);
                        }
                    }
                    w.endArray(true);
                } else {
                    w.key("left", false);
                    writeBoolExpr(w, expr.getLeft());
                    w.key("right", false);
                    writeBoolExpr(w, expr.getRight());
                }
                break;
            }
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
                w.key("left", false);
                writeBoolExpr(w, expr.getLeft());
                w.key("right", false);
                writeBoolExpr(w, expr.getRight());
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
                w.key("left", false);
                writeBoolExpr(w, expr.getLeft());
                break;
            case MATH_UNARY:
                w.key("prop", false).writeString(expr.getInfoProp() == null ? "ABS" : expr.getInfoProp());
                w.key("left", false);
                if (expr.getLeft() != null) {
                    writeExpr(w, expr.getLeft());
                } else {
                    w.writeNumber(0.0);
                }
                break;
            case VEC3_UNARY:
                w.key("prop", false).writeString(expr.getInfoProp() == null ? "LENGTH" : expr.getInfoProp());
                if (expr.getLeft() != null) {
                    w.key("left", false);
                    writeExpr(w, expr.getLeft());
                }
                break;
            case VEC3_BINARY:
                w.key("prop", false).writeString(expr.getInfoProp() == null ? "DOT" : expr.getInfoProp());
                if (expr.getLeft() != null) {
                    w.key("left", false);
                    writeExpr(w, expr.getLeft());
                }
                if (expr.getRight() != null) {
                    w.key("right", false);
                    writeExpr(w, expr.getRight());
                }
                break;
            case FIND_HOTBAR_SLOT:
            case FIND_INVENTORY_SLOT:
                w.key("itemId", false);
                writeExpr(w, expr.getItemIdExpr());
                break;
            case GET_TARGETED_BLOCK:
                w.key("maxDistance", false);
                writeExpr(w, expr.getMaxDistanceExpr());
                break;
            case IS_KEY_DOWN:
                if (expr.getKeyCombo() != null && !expr.getKeyCombo().trim().isEmpty()) {
                    w.key("combo", false).writeString(expr.getKeyCombo());
                } else if (expr.getLogicalKey() != null) {
                    w.key("key", false).writeString(expr.getLogicalKey().name());
                } else {
                    w.key("combo", false).writeString("W");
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
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                break;
            case INFO_EFFECT:
                w.key("effectId", false);
                writeExpr(w, expr.getItemIdExpr());
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                break;
            case INFO_HAS_EFFECT:
                w.key("effectId", false);
                writeExpr(w, expr.getItemIdExpr());
                break;
            case INFO_ARMOR:
                w.key("target", false).writeString(expr.getInfoTarget() == null
                        ? InfoCatalog.defaultSecondaryKey(expr.getOp()) : expr.getInfoTarget());
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                break;
            case INFO_SLOT:
                w.key("target", false).writeString(expr.getInfoTarget() == null
                        ? InfoCatalog.defaultSecondaryKey(expr.getOp()) : expr.getInfoTarget());
                w.key("slot", false);
                writeExpr(w, expr.getIndexExpr());
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                break;
            case INFO_ITEM:
                w.key("itemId", false);
                writeExpr(w, expr.getItemIdExpr());
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                break;
            case INFO_TARGET:
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                w.key("maxDistance", false);
                writeExpr(w, expr.getMaxDistanceExpr());
                break;
            case INFO_BLOCK_AT:
            case INFO_BLOCK_STATE:
                w.key("pos", false);
                writeExpr(w, expr.getLeft());
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                break;
            case INFO_FIND_BLOCK:
                w.key("blockId", false);
                writeExpr(w, expr.getItemIdExpr());
                w.key("radius", false);
                writeExpr(w, expr.getMaxDistanceExpr());
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                break;
            case INFO_NEAREST_ENTITY:
            case INFO_NEAREST_ENTITY_STATE:
                w.key("target", false).writeString(expr.getInfoTarget() == null
                        ? InfoCatalog.defaultSecondaryKey(expr.getOp()) : expr.getInfoTarget());
                w.key("radius", false);
                writeExpr(w, expr.getMaxDistanceExpr());
                w.key("prop", false).writeString(expr.getInfoProp() == null
                        ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : expr.getInfoProp());
                break;
            case INFO_BARITONE_RUNNING:
                break;
            default:
                break;
        }
        w.endObject(true);
    }
}
