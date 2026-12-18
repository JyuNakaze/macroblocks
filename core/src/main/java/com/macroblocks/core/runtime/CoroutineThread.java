package com.macroblocks.core.runtime;

import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.bridge.Vec3d;
import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockParam;
import com.macroblocks.core.ir.ExprNode;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.ThreadDef;
import com.macroblocks.core.value.MacroList;
import com.macroblocks.core.value.MacroValue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Stackful coroutine virtual machine instance executing one ThreadDef.
 */
final class CoroutineThread {
    interface BroadcastSink {
        void emit(String message);
    }

    static final class StepContext {
        final ScriptIr script;
        final IMcBridge bridge;
        final VariableStore variableStore;
        final InputArbitrator inputArbitrator;
        final ExecutionConfig config;
        final BroadcastSink broadcastSink;
        final long currentTick;
        final long tickStartNanos;
        final java.util.function.LongSupplier nanoClock;
        final Consumer<String> debugWarningSink;

        int tickGasUsed;
        int tickGasLimit;
        boolean hitGasLimit;
        boolean hitTimeLimit;

        StepContext(
                ScriptIr script,
                IMcBridge bridge,
                VariableStore variableStore,
                InputArbitrator inputArbitrator,
                ExecutionConfig config,
                BroadcastSink broadcastSink,
                long currentTick,
                long tickStartNanos,
                java.util.function.LongSupplier nanoClock,
                int tickGasUsed,
                int tickGasLimit
        ) {
            this.script = script;
            this.bridge = bridge;
            this.variableStore = variableStore;
            this.inputArbitrator = inputArbitrator;
            this.config = config;
            this.broadcastSink = broadcastSink;
            this.currentTick = currentTick;
            this.tickStartNanos = tickStartNanos;
            this.nanoClock = nanoClock;
            this.tickGasUsed = tickGasUsed;
            this.tickGasLimit = tickGasLimit;
            this.debugWarningSink = new Consumer<String>() {
                @Override
                public void accept(String msg) {
                    StepContext.this.bridge.showClientLog(msg, LogLevel.DEBUG);
                }
            };
        }

        boolean canContinue(int threadGasRemaining) {
            if (threadGasRemaining <= 0) {
                return false;
            }
            if (tickGasUsed >= tickGasLimit) {
                hitGasLimit = true;
                return false;
            }
            if ((nanoClock.getAsLong() - tickStartNanos) >= config.getMaxTickDurationNanos()) {
                hitTimeLimit = true;
                return false;
            }
            return true;
        }

        void chargeGas(int cost) {
            tickGasUsed += Math.max(0, cost);
            if (tickGasUsed >= tickGasLimit) {
                hitGasLimit = true;
            }
        }
    }

    private final String instanceId;
    private final ThreadDef threadDef;
    private final List<ExecutionFrame> stack = new ArrayList<ExecutionFrame>();

    private ThreadState state = ThreadState.RUNNING;
    private int waitTicksRemaining;
    private int holdTicksRemaining;
    private LogicalKey heldKey;
    private String waitingItemId;
    private int itemPollCooldown;
    private String errorMessage;
    private int callDepth;

    CoroutineThread(String instanceId, ThreadDef threadDef) {
        this.instanceId = instanceId;
        this.threadDef = threadDef;
        this.stack.add(new ExecutionFrame(
                ExecutionFrame.Kind.ROOT_BODY,
                threadDef.getBody(),
                null,
                null,
                0,
                0L
        ));
    }

    String getInstanceId() {
        return instanceId;
    }

    ThreadDef getThreadDef() {
        return threadDef;
    }

    int getPriority() {
        return threadDef.getOnStart().getPriority();
    }

    ThreadState getState() {
        return state;
    }

    boolean isAlive() {
        return state != ThreadState.STOPPED && state != ThreadState.ERROR;
    }

    void stop() {
        state = ThreadState.STOPPED;
        waitingItemId = null;
        heldKey = null;
        holdTicksRemaining = 0;
        waitTicksRemaining = 0;
    }

    void beginTick() {
        if (state == ThreadState.YIELDED) {
            state = ThreadState.RUNNING;
        }
    }

    /**
     * Executes up to threadGasBudget gas in the current tick.
     *
     * @return true if this thread yielded/blocked/stopped for the tick; false if it paused only due to quantum.
     */
    boolean runSlice(StepContext ctx, int threadGasBudget) {
        if (!isAlive()) {
            return true;
        }
        int startGas = ctx.tickGasUsed;
        int localBudget = Math.max(1, threadGasBudget);

        // Handle multi-tick blocking states at the start of a tick.
        if (state == ThreadState.HOLDING_KEY) {
            if (holdTicksRemaining > 0) {
                ctx.inputArbitrator.requestKeyHold(threadDef.getId(), getPriority(), heldKey);
                holdTicksRemaining--;
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                return true;
            }
            // Hold duration finished on previous tick; advance past KEY_HOLD and keep running.
            heldKey = null;
            state = ThreadState.RUNNING;
            advanceTopPc();
        } else if (state == ThreadState.WAITING_TICKS) {
            if (waitTicksRemaining > 0) {
                waitTicksRemaining--;
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                return true;
            }
            state = ThreadState.RUNNING;
            advanceTopPc();
        } else if (state == ThreadState.WAITING_ITEM) {
            if (itemPollCooldown > 0) {
                itemPollCooldown--;
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                return true;
            }
            int slot = ctx.bridge.findHotbarSlotByItemId(waitingItemId);
            ctx.chargeGas(GasCosts.INVENTORY_SCAN);
            if (slot >= 0 && slot <= 8) {
                ctx.inputArbitrator.requestHotbarSlot(threadDef.getId(), getPriority(), slot);
                waitingItemId = null;
                state = ThreadState.RUNNING;
                advanceTopPc();
            } else {
                itemPollCooldown = ctx.config.getItemPollIntervalTicks();
                return true;
            }
        } else if (state == ThreadState.WAITING_CONDITION) {
            BlockNode current = topBlock();
            if (current == null || current.getOp() != BlockOp.WAIT_UNTIL) {
                state = ThreadState.RUNNING;
            } else {
                boolean satisfied = evaluateExpr(current.getCondition(), ctx).asBoolean();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (satisfied) {
                    state = ThreadState.RUNNING;
                    advanceTopPc();
                } else {
                    return true;
                }
            }
        }

        while (state == ThreadState.RUNNING) {
            int spentBySlice = ctx.tickGasUsed - startGas;
            if (!ctx.canContinue(localBudget - spentBySlice)) {
                return false;
            }
            if (stack.isEmpty()) {
                state = ThreadState.STOPPED;
                return true;
            }

            ExecutionFrame top = stack.get(stack.size() - 1);
            if (top.pc >= top.blocks.size()) {
                if (!handleFrameEnd(top, ctx)) {
                    // Yielded at loop back-edge.
                    return true;
                }
                continue;
            }

            BlockNode block = top.blocks.get(top.pc);
            boolean yieldedOrBlocked = executeBlock(top, block, ctx);
            if (yieldedOrBlocked) {
                return true;
            }
        }
        return true;
    }

    private boolean handleFrameEnd(ExecutionFrame top, StepContext ctx) {
        switch (top.kind) {
            case ROOT_BODY:
                stack.remove(stack.size() - 1);
                if (stack.isEmpty()) {
                    state = ThreadState.STOPPED;
                    return false;
                }
                return true;
            case IF_BRANCH:
                stack.remove(stack.size() - 1);
                return true;
            case CUSTOM_CALL:
                stack.remove(stack.size() - 1);
                callDepth = Math.max(0, callDepth - 1);
                advanceTopPc();
                return true;
            case WHILE_LOOP:
                if (top.ownerBlock.isAutoYield() && ctx.currentTick == top.iterStartTick) {
                    ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                    state = ThreadState.YIELDED;
                    return false;
                }
                boolean cond = evaluateExpr(top.ownerBlock.getCondition(), ctx).asBoolean();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (cond) {
                    top.pc = 0;
                    top.iterStartTick = ctx.currentTick;
                } else {
                    stack.remove(stack.size() - 1);
                }
                return true;
            case REPEAT_LOOP:
                if (top.remainingRepeats <= 0) {
                    ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                    stack.remove(stack.size() - 1);
                    return true;
                }
                if (top.ownerBlock.isAutoYield() && ctx.currentTick == top.iterStartTick) {
                    ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                    state = ThreadState.YIELDED;
                    return false;
                }
                top.remainingRepeats--;
                top.pc = 0;
                top.iterStartTick = ctx.currentTick;
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                return true;
            case FOR_LOOP: {
                double nextVal = top.loopCurrent + top.loopStep;
                boolean keepGoing = top.loopStep > 0
                        ? (nextVal <= top.loopEnd + 1e-9)
                        : (nextVal >= top.loopEnd - 1e-9);
                if (!keepGoing) {
                    ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                    stack.remove(stack.size() - 1);
                    return true;
                }
                if (top.ownerBlock.isAutoYield() && ctx.currentTick == top.iterStartTick) {
                    ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                    state = ThreadState.YIELDED;
                    return false;
                }
                top.loopCurrent = nextVal;
                if (top.locals != null && top.loopVarName != null) {
                    top.locals.put(top.loopVarName, MacroValue.ofNumber(nextVal));
                }
                top.pc = 0;
                top.iterStartTick = ctx.currentTick;
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                return true;
            }
            default:
                stack.remove(stack.size() - 1);
                return true;
        }
    }

    private boolean executeBlock(ExecutionFrame frame, BlockNode block, StepContext ctx) {
        BlockOp op = block.getOp();
        if (op != BlockOp.IF && op != BlockOp.ELSE_IF && op != BlockOp.ELSE) {
            frame.lastIfChainMatched = false;
        }
        switch (op) {
            case IF: {
                boolean cond = evaluateExpr(block.getCondition(), ctx).asBoolean();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                if (cond) {
                    frame.lastIfChainMatched = true;
                    if (!block.getDoBlocks().isEmpty()) {
                        stack.add(new ExecutionFrame(
                                ExecutionFrame.Kind.IF_BRANCH,
                                block.getDoBlocks(),
                                block,
                                null,
                                0,
                                ctx.currentTick
                        ));
                    }
                } else if (!block.getElseBlocks().isEmpty()) {
                    frame.lastIfChainMatched = true;
                    stack.add(new ExecutionFrame(
                            ExecutionFrame.Kind.IF_BRANCH,
                            block.getElseBlocks(),
                            block,
                            null,
                            0,
                            ctx.currentTick
                    ));
                } else {
                    frame.lastIfChainMatched = false;
                }
                return false;
            }
            case ELSE_IF: {
                frame.pc++;
                if (frame.lastIfChainMatched) {
                    ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                    return false;
                }
                boolean cond = evaluateExpr(block.getCondition(), ctx).asBoolean();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (cond) {
                    frame.lastIfChainMatched = true;
                    if (!block.getDoBlocks().isEmpty()) {
                        stack.add(new ExecutionFrame(
                                ExecutionFrame.Kind.IF_BRANCH,
                                block.getDoBlocks(),
                                block,
                                null,
                                0,
                                ctx.currentTick
                        ));
                    }
                }
                return false;
            }
            case ELSE: {
                frame.pc++;
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (!frame.lastIfChainMatched) {
                    frame.lastIfChainMatched = true;
                    if (!block.getDoBlocks().isEmpty()) {
                        stack.add(new ExecutionFrame(
                                ExecutionFrame.Kind.IF_BRANCH,
                                block.getDoBlocks(),
                                block,
                                null,
                                0,
                                ctx.currentTick
                        ));
                    }
                }
                return false;
            }
            case FOR: {
                double start = evaluateExpr(block.getFromExpr(), ctx).asNumber();
                double end = evaluateExpr(block.getToExpr(), ctx).asNumber();
                double step = evaluateExpr(block.getStepExpr(), ctx).asNumber();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                if (!Double.isNaN(start) && !Double.isNaN(end) && !Double.isNaN(step) && step != 0.0) {
                    boolean valid = step > 0 ? (start <= end + 1e-9) : (start >= end - 1e-9);
                    if (valid) {
                        String loopVar = (block.getVarName() == null || block.getVarName().trim().isEmpty())
                                ? "i"
                                : block.getVarName().trim();
                        Map<String, MacroValue> locals = new LinkedHashMap<String, MacroValue>();
                        locals.put(loopVar, MacroValue.ofNumber(start));
                        ExecutionFrame loopFrame = new ExecutionFrame(
                                ExecutionFrame.Kind.FOR_LOOP,
                                block.getDoBlocks(),
                                block,
                                locals,
                                0,
                                ctx.currentTick
                        );
                        loopFrame.loopVarName = loopVar;
                        loopFrame.loopCurrent = start;
                        loopFrame.loopEnd = end;
                        loopFrame.loopStep = step;
                        stack.add(loopFrame);
                    }
                }
                return false;
            }
            case WHILE: {
                boolean cond = evaluateExpr(block.getCondition(), ctx).asBoolean();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                if (cond) {
                    stack.add(new ExecutionFrame(
                            ExecutionFrame.Kind.WHILE_LOOP,
                            block.getDoBlocks(),
                            block,
                            null,
                            0,
                            ctx.currentTick
                    ));
                }
                return false;
            }
            case REPEAT: {
                int count = (int) Math.floor(evaluateExpr(block.getCountExpr(), ctx).asNumber());
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                if (count > 0) {
                    stack.add(new ExecutionFrame(
                            ExecutionFrame.Kind.REPEAT_LOOP,
                            block.getDoBlocks(),
                            block,
                            null,
                            count - 1,
                            ctx.currentTick
                    ));
                }
                return false;
            }
            case WAIT_TICKS: {
                int ticks = (int) Math.floor(evaluateExpr(block.getTicksExpr(), ctx).asNumber());
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (ticks <= 0) {
                    frame.pc++;
                    return false;
                }
                waitTicksRemaining = ticks - 1;
                state = ThreadState.WAITING_TICKS;
                return true;
            }
            case WAIT_UNTIL: {
                boolean cond = evaluateExpr(block.getCondition(), ctx).asBoolean();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (cond) {
                    frame.pc++;
                    return false;
                }
                if (block.isAutoYield()) {
                    state = ThreadState.WAITING_CONDITION;
                    return true;
                }
                return false;
            }
            case YIELD:
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                state = ThreadState.YIELDED;
                return true;
            case STOP_THREAD:
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                stop();
                return true;
            case BREAK: {
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                while (!stack.isEmpty()) {
                    ExecutionFrame popped = stack.remove(stack.size() - 1);
                    if (popped.kind == ExecutionFrame.Kind.WHILE_LOOP
                            || popped.kind == ExecutionFrame.Kind.REPEAT_LOOP
                            || popped.kind == ExecutionFrame.Kind.FOR_LOOP) {
                        break;
                    }
                    if (popped.kind == ExecutionFrame.Kind.CUSTOM_CALL) {
                        callDepth = Math.max(0, callDepth - 1);
                    }
                }
                if (stack.isEmpty()) {
                    stop();
                    return true;
                }
                return false;
            }
            case CONTINUE: {
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                while (!stack.isEmpty()) {
                    ExecutionFrame top = stack.get(stack.size() - 1);
                    if (top.kind == ExecutionFrame.Kind.WHILE_LOOP
                            || top.kind == ExecutionFrame.Kind.REPEAT_LOOP
                            || top.kind == ExecutionFrame.Kind.FOR_LOOP) {
                        top.pc = top.blocks.size();
                        return false;
                    }
                    ExecutionFrame popped = stack.remove(stack.size() - 1);
                    if (popped.kind == ExecutionFrame.Kind.CUSTOM_CALL) {
                        callDepth = Math.max(0, callDepth - 1);
                    }
                }
                stop();
                return true;
            }
            case SET_VAR: {
                MacroValue value = evaluateExpr(block.getValueExpr(), ctx).deepCopy();
                setVar(block.getVarName(), value, ctx.variableStore);
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                return false;
            }
            case CHANGE_VAR: {
                double delta = evaluateExpr(block.getValueExpr(), ctx).asNumber();
                double current = getVar(block.getVarName(), ctx.variableStore).asNumber();
                setVar(block.getVarName(), MacroValue.ofNumber(current + delta), ctx.variableStore);
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                return false;
            }
            case LIST_APPEND: {
                MacroList list = getOrCreateList(block.getVarName(), ctx);
                MacroValue value = evaluateExpr(block.getValueExpr(), ctx).deepCopy();
                list.append(value);
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                return false;
            }
            case LIST_SET: {
                MacroList list = getOrCreateList(block.getVarName(), ctx);
                int index = (int) Math.floor(evaluateExpr(block.getIndexExpr(), ctx).asNumber());
                MacroValue value = evaluateExpr(block.getValueExpr(), ctx).deepCopy();
                list.set(index, value, ctx.debugWarningSink);
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                return false;
            }
            case LIST_REMOVE: {
                MacroList list = getOrCreateList(block.getVarName(), ctx);
                int index = (int) Math.floor(evaluateExpr(block.getIndexExpr(), ctx).asNumber());
                list.removeAt(index, ctx.debugWarningSink);
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                return false;
            }
            case LIST_CLEAR: {
                MacroList list = getOrCreateList(block.getVarName(), ctx);
                list.clear();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                frame.pc++;
                return false;
            }
            case CALL_CUSTOM: {
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                CustomBlockDef def = ctx.script.findCustomBlock(block.getCustomBlockName());
                if (def == null) {
                    failWithError("Unknown custom block: " + block.getCustomBlockName(), ctx.bridge);
                    return true;
                }
                if (callDepth >= ctx.config.getMaxRecursionDepth()) {
                    failWithError(
                            "Max recursion depth (" + ctx.config.getMaxRecursionDepth() + ") exceeded in thread '"
                                    + threadDef.getId() + "'",
                            ctx.bridge
                    );
                    return true;
                }
                Map<String, MacroValue> locals = new LinkedHashMap<String, MacroValue>();
                List<CustomBlockParam> params = def.getParams();
                List<ExprNode> args = block.getArgs();
                for (int i = 0; i < params.size(); i++) {
                    CustomBlockParam param = params.get(i);
                    MacroValue argVal = (i < args.size())
                            ? evaluateExpr(args.get(i), ctx).deepCopy()
                            : MacroValue.defaultFor(param.getType());
                    locals.put(param.getName(), argVal);
                }
                callDepth++;
                stack.add(new ExecutionFrame(
                        ExecutionFrame.Kind.CUSTOM_CALL,
                        def.getBody(),
                        block,
                        locals,
                        0,
                        ctx.currentTick
                ));
                return false;
            }
            case RETURN: {
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                boolean returnedFromCustom = false;
                while (!stack.isEmpty()) {
                    ExecutionFrame popped = stack.remove(stack.size() - 1);
                    if (popped.kind == ExecutionFrame.Kind.CUSTOM_CALL) {
                        callDepth = Math.max(0, callDepth - 1);
                        returnedFromCustom = true;
                        break;
                    }
                }
                if (!returnedFromCustom || stack.isEmpty()) {
                    stop();
                    return true;
                }
                advanceTopPc();
                return false;
            }
            case BROADCAST: {
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                ctx.broadcastSink.emit(block.getMessage());
                frame.pc++;
                return false;
            }
            case KEY_HOLD: {
                int ticks = (int) Math.floor(evaluateExpr(block.getTicksExpr(), ctx).asNumber());
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (ticks <= 0) {
                    frame.pc++;
                    return false;
                }
                heldKey = block.getLogicalKey();
                ctx.inputArbitrator.requestKeyHold(threadDef.getId(), getPriority(), heldKey);
                holdTicksRemaining = ticks - 1;
                state = ThreadState.HOLDING_KEY;
                return true;
            }
            case KEY_PRESS: {
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                ctx.inputArbitrator.requestKeyHold(threadDef.getId(), getPriority(), block.getLogicalKey());
                frame.pc++;
                state = ThreadState.YIELDED;
                return true;
            }
            case SELECT_ITEM: {
                String itemId = evaluateExpr(block.getItemIdExpr(), ctx).asString();
                int slot = ctx.bridge.findHotbarSlotByItemId(itemId);
                ctx.chargeGas(GasCosts.INVENTORY_SCAN);
                if (slot >= 0 && slot <= 8) {
                    ctx.inputArbitrator.requestHotbarSlot(threadDef.getId(), getPriority(), slot);
                    frame.pc++;
                    return false;
                }
                waitingItemId = itemId;
                itemPollCooldown = ctx.config.getItemPollIntervalTicks();
                state = ThreadState.WAITING_ITEM;
                ctx.bridge.showClientLog(
                        "Thread '" + threadDef.getName() + "' waiting for item: " + itemId,
                        LogLevel.INFO
                );
                return true;
            }
            case SELECT_SLOT: {
                int slot = (int) Math.floor(evaluateExpr(block.getSlotExpr(), ctx).asNumber());
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                ctx.inputArbitrator.requestHotbarSlot(threadDef.getId(), getPriority(), slot);
                frame.pc++;
                return false;
            }
            case SMOOTH_LOOK: {
                float yaw = (float) evaluateExpr(block.getYawExpr(), ctx).asNumber();
                float pitch = (float) evaluateExpr(block.getPitchExpr(), ctx).asNumber();
                int duration = (int) Math.floor(evaluateExpr(block.getDurationTicksExpr(), ctx).asNumber());
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                ctx.inputArbitrator.requestSmoothLook(threadDef.getId(), getPriority(), yaw, pitch, duration);
                frame.pc++;
                return false;
            }
            case LOG: {
                String msg = evaluateExpr(block.getValueExpr(), ctx).asString();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                ctx.bridge.showClientLog(msg, block.getLogLevel());
                frame.pc++;
                return false;
            }
            case SEND_CHAT: {
                String msg = evaluateExpr(block.getValueExpr(), ctx).asString();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (!msg.isEmpty()) {
                    ctx.bridge.sendChatMessage(msg);
                }
                frame.pc++;
                return false;
            }
            case RUN_COMMAND: {
                String cmd = evaluateExpr(block.getValueExpr(), ctx).asString();
                ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                if (!cmd.trim().isEmpty()) {
                    ctx.bridge.runCommand(cmd.trim());
                }
                frame.pc++;
                return false;
            }
            case DROP_ITEM: {
                if (block.getItemIdExpr() != null) {
                    String itemId = evaluateExpr(block.getItemIdExpr(), ctx).asString();
                    if (!itemId.isEmpty()) {
                        int slot = ctx.bridge.findHotbarSlotByItemId(itemId);
                        ctx.chargeGas(GasCosts.INVENTORY_SCAN);
                        if (slot < 0 || slot > 8) {
                            waitingItemId = itemId;
                            itemPollCooldown = ctx.config.getItemPollIntervalTicks();
                            state = ThreadState.WAITING_ITEM;
                            ctx.bridge.showClientLog(
                                    "Thread '" + threadDef.getName() + "' waiting for item to drop: " + itemId,
                                    LogLevel.INFO
                            );
                            return true;
                        }
                        ctx.inputArbitrator.requestHotbarSlot(threadDef.getId(), getPriority(), slot);
                    }
                } else {
                    ctx.chargeGas(GasCosts.LIGHTWEIGHT);
                }
                ctx.inputArbitrator.requestKeyHold(threadDef.getId(), getPriority(), LogicalKey.DROP);
                frame.pc++;
                state = ThreadState.YIELDED;
                return true;
            }
            default:
                failWithError("Unsupported BlockOp: " + block.getOp(), ctx.bridge);
                return true;
        }
    }

    private MacroValue evaluateExpr(ExprNode expr, StepContext ctx) {
        return evaluateExprWithStack(expr, ctx, stack);
    }

    static MacroValue evaluateGlobalExpr(ExprNode expr, StepContext ctx) {
        return evaluateExprWithStack(expr, ctx, null);
    }

    private static MacroValue evaluateExprWithStack(
            ExprNode expr,
            StepContext ctx,
            List<ExecutionFrame> stack
    ) {
        if (expr == null) {
            return MacroValue.ofNumber(0.0);
        }
        ExprOp op = expr.getOp();
        switch (op) {
            case CONST_NUMBER:
                return MacroValue.ofNumber(expr.getNumberValue());
            case CONST_BOOL:
                return MacroValue.ofBoolean(expr.getBooleanValue());
            case CONST_STRING:
                return MacroValue.ofString(expr.getStringValue());
            case CONST_VEC3: {
                double x = evaluateExprWithStack(expr.getXExpr(), ctx, stack).asNumber();
                double y = evaluateExprWithStack(expr.getYExpr(), ctx, stack).asNumber();
                double z = evaluateExprWithStack(expr.getZExpr(), ctx, stack).asNumber();
                return MacroValue.ofVector3(x, y, z);
            }
            case GET_VAR:
                return getVarFromStack(expr.getName(), ctx.variableStore, stack);
            case LIST_GET: {
                MacroList list = getVarFromStack(expr.getName(), ctx.variableStore, stack).asList();
                int index = (int) Math.floor(evaluateExprWithStack(expr.getIndexExpr(), ctx, stack).asNumber());
                return list.get(index, ctx.debugWarningSink);
            }
            case LIST_LENGTH: {
                MacroValue val = getVarFromStack(expr.getName(), ctx.variableStore, stack);
                return MacroValue.ofNumber(val.getType() == com.macroblocks.core.value.ValueType.LIST
                        ? val.asList().size()
                        : 0.0);
            }
            case ADD:
                return MacroValue.ofNumber(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()
                                + evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                );
            case SUB:
                return MacroValue.ofNumber(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()
                                - evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                );
            case MUL:
                return MacroValue.ofNumber(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()
                                * evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                );
            case DIV: {
                double left = evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber();
                double right = evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber();
                if (right == 0.0) {
                    return MacroValue.ofNumber(0.0);
                }
                return MacroValue.ofNumber(left / right);
            }
            case MOD: {
                double left = evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber();
                double right = evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber();
                if (right == 0.0) {
                    return MacroValue.ofNumber(0.0);
                }
                return MacroValue.ofNumber(left % right);
            }
            case POW: {
                double left = evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber();
                double right = evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber();
                return MacroValue.ofNumber(Math.pow(left, right));
            }
            case NEG:
                return MacroValue.ofNumber(-evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber());
            case ABS:
                return MacroValue.ofNumber(Math.abs(evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()));
            case FLOOR:
                return MacroValue.ofNumber(Math.floor(evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()));
            case CEIL:
                return MacroValue.ofNumber(Math.ceil(evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()));
            case ROUND:
                return MacroValue.ofNumber(Math.rint(evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()));
            case SQRT: {
                double v = evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber();
                if (v < 0.0) {
                    ctx.bridge.showClientLog("SQRT of negative value: " + v + " -> 0.0", LogLevel.DEBUG);
                    return MacroValue.ofNumber(0.0);
                }
                return MacroValue.ofNumber(Math.sqrt(v));
            }
            case MIN:
                return MacroValue.ofNumber(Math.min(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber(),
                        evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                ));
            case MAX:
                return MacroValue.ofNumber(Math.max(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber(),
                        evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                ));
            case CONCAT:
                return MacroValue.ofString(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asString()
                                + evaluateExprWithStack(expr.getRight(), ctx, stack).asString()
                );
            case STR_LENGTH:
                return MacroValue.ofNumber(evaluateExprWithStack(expr.getLeft(), ctx, stack).asString().length());
            case VEC3_X:
                return MacroValue.ofNumber(evaluateExprWithStack(expr.getLeft(), ctx, stack).asVector3().x);
            case VEC3_Y:
                return MacroValue.ofNumber(evaluateExprWithStack(expr.getLeft(), ctx, stack).asVector3().y);
            case VEC3_Z:
                return MacroValue.ofNumber(evaluateExprWithStack(expr.getLeft(), ctx, stack).asVector3().z);
            case VEC3_ADD:
                return MacroValue.ofVector3(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asVector3()
                                .add(evaluateExprWithStack(expr.getRight(), ctx, stack).asVector3())
                );
            case VEC3_SUB:
                return MacroValue.ofVector3(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asVector3()
                                .sub(evaluateExprWithStack(expr.getRight(), ctx, stack).asVector3())
                );
            case VEC3_SCALE:
                return MacroValue.ofVector3(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asVector3()
                                .scale(evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber())
                );
            case VEC3_LENGTH:
                return MacroValue.ofNumber(evaluateExprWithStack(expr.getLeft(), ctx, stack).asVector3().length());
            case VEC3_DISTANCE:
                return MacroValue.ofNumber(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asVector3()
                                .distanceTo(evaluateExprWithStack(expr.getRight(), ctx, stack).asVector3())
                );
            case EQ:
                return MacroValue.ofBoolean(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack)
                                .valueEquals(evaluateExprWithStack(expr.getRight(), ctx, stack))
                );
            case NEQ:
                return MacroValue.ofBoolean(
                        !evaluateExprWithStack(expr.getLeft(), ctx, stack)
                                .valueEquals(evaluateExprWithStack(expr.getRight(), ctx, stack))
                );
            case LT:
                return MacroValue.ofBoolean(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()
                                < evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                );
            case LTE:
                return MacroValue.ofBoolean(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()
                                <= evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                );
            case GT:
                return MacroValue.ofBoolean(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()
                                > evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                );
            case GTE:
                return MacroValue.ofBoolean(
                        evaluateExprWithStack(expr.getLeft(), ctx, stack).asNumber()
                                >= evaluateExprWithStack(expr.getRight(), ctx, stack).asNumber()
                );
            case AND: {
                boolean left = evaluateExprWithStack(expr.getLeft(), ctx, stack).asBoolean();
                if (!left) {
                    return MacroValue.ofBoolean(false);
                }
                return MacroValue.ofBoolean(evaluateExprWithStack(expr.getRight(), ctx, stack).asBoolean());
            }
            case OR: {
                boolean left = evaluateExprWithStack(expr.getLeft(), ctx, stack).asBoolean();
                if (left) {
                    return MacroValue.ofBoolean(true);
                }
                return MacroValue.ofBoolean(evaluateExprWithStack(expr.getRight(), ctx, stack).asBoolean());
            }
            case XOR: {
                boolean left = evaluateExprWithStack(expr.getLeft(), ctx, stack).asBoolean();
                boolean right = evaluateExprWithStack(expr.getRight(), ctx, stack).asBoolean();
                return MacroValue.ofBoolean(left ^ right);
            }
            case NOT:
                return MacroValue.ofBoolean(!evaluateExprWithStack(expr.getLeft(), ctx, stack).asBoolean());
            case GET_PLAYER_POS:
                return MacroValue.ofVector3(ctx.bridge.getPlayerPos());
            case GET_PLAYER_YAW:
                return MacroValue.ofNumber(ctx.bridge.getPlayerYaw());
            case GET_PLAYER_PITCH:
                return MacroValue.ofNumber(ctx.bridge.getPlayerPitch());
            case GET_PLAYER_HEALTH:
                return MacroValue.ofNumber(ctx.bridge.getPlayerHealth());
            case GET_PLAYER_HUNGER:
                return MacroValue.ofNumber(ctx.bridge.getPlayerHunger());
            case FIND_HOTBAR_SLOT: {
                String itemId = evaluateExprWithStack(expr.getItemIdExpr(), ctx, stack).asString();
                ctx.chargeGas(GasCosts.INVENTORY_SCAN - GasCosts.LIGHTWEIGHT);
                return MacroValue.ofNumber(ctx.bridge.findHotbarSlotByItemId(itemId));
            }
            case FIND_INVENTORY_SLOT: {
                String itemId = evaluateExprWithStack(expr.getItemIdExpr(), ctx, stack).asString();
                ctx.chargeGas(GasCosts.DEEP_INVENTORY_SCAN - GasCosts.LIGHTWEIGHT);
                return MacroValue.ofNumber(ctx.bridge.findInventorySlotByItemId(itemId));
            }
            case GET_TARGETED_BLOCK: {
                double maxDist = evaluateExprWithStack(expr.getMaxDistanceExpr(), ctx, stack).asNumber();
                ctx.chargeGas(GasCosts.RAYCAST - GasCosts.LIGHTWEIGHT);
                String blockId = ctx.bridge.getTargetedBlockId(maxDist);
                return MacroValue.ofString(blockId == null ? "" : blockId);
            }
            case IS_KEY_DOWN:
                return MacroValue.ofBoolean(ctx.bridge.isRealKeyDown(expr.getLogicalKey()));
            case IS_GUI_OPEN:
                return MacroValue.ofBoolean(ctx.bridge.isGuiOpen());
            case IS_WINDOW_FOCUSED:
                return MacroValue.ofBoolean(ctx.bridge.isWindowFocused());
            default:
                return MacroValue.ofNumber(0.0);
        }
    }

    private MacroValue getVar(String name, VariableStore store) {
        return getVarFromStack(name, store, stack);
    }

    private static MacroValue getVarFromStack(
            String name,
            VariableStore store,
            List<ExecutionFrame> stack
    ) {
        if (stack != null) {
            for (int i = stack.size() - 1; i >= 0; i--) {
                ExecutionFrame frame = stack.get(i);
                if (frame.locals != null && frame.locals.containsKey(name)) {
                    return frame.locals.get(name);
                }
            }
        }
        return store.get(name);
    }

    private void setVar(String name, MacroValue value, VariableStore store) {
        for (int i = stack.size() - 1; i >= 0; i--) {
            ExecutionFrame frame = stack.get(i);
            if (frame.locals != null && frame.locals.containsKey(name)) {
                frame.locals.put(name, value);
                return;
            }
        }
        store.set(name, value);
    }

    private MacroList getOrCreateList(String name, StepContext ctx) {
        MacroValue existing = getVar(name, ctx.variableStore);
        if (existing.getType() == com.macroblocks.core.value.ValueType.LIST) {
            return existing.asList();
        }
        MacroList created = new MacroList(ctx.config.getDefaultListCapacity());
        setVar(name, MacroValue.ofList(created), ctx.variableStore);
        return created;
    }

    private void advanceTopPc() {
        if (!stack.isEmpty()) {
            stack.get(stack.size() - 1).pc++;
        }
    }

    private BlockNode topBlock() {
        if (stack.isEmpty()) {
            return null;
        }
        return stack.get(stack.size() - 1).currentBlock();
    }

    private void failWithError(String message, IMcBridge bridge) {
        this.state = ThreadState.ERROR;
        this.errorMessage = message;
        this.waitingItemId = null;
        this.heldKey = null;
        bridge.showClientLog(message, LogLevel.ERROR);
    }

    ThreadSnapshot snapshot() {
        BlockNode block = topBlock();
        return new ThreadSnapshot(
                instanceId,
                threadDef.getId(),
                threadDef.getName(),
                getPriority(),
                state,
                block == null ? null : block.getId(),
                waitingItemId,
                errorMessage,
                callDepth
        );
    }
}
