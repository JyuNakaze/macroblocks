package com.macroblocks.core.ir;

import com.macroblocks.core.bridge.Vec3d;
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
            case ADD:
            case SUB:
            case MUL:
            case DIV:
            case MOD:
            case POW:
            case MIN:
            case MAX:
            case CONCAT:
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
                w.key("key", false).writeString(expr.getLogicalKey().name());
                break;
            case GET_PLAYER_POS:
            case GET_PLAYER_YAW:
            case GET_PLAYER_PITCH:
            case GET_PLAYER_HEALTH:
            case GET_PLAYER_HUNGER:
            case IS_GUI_OPEN:
            case IS_WINDOW_FOCUSED:
                break;
            default:
                break;
        }
        w.endObject(true);
    }
}
