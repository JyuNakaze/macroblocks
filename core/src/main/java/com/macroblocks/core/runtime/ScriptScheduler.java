package com.macroblocks.core.runtime;

import com.macroblocks.core.bridge.IMcBridge;
import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.ir.ExprNode;
import com.macroblocks.core.ir.ReentryPolicy;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.ThreadDef;
import com.macroblocks.core.ir.TriggerType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * 20Hz Vizzy-style coroutine scheduler with weighted gas, 1.5ms wall-clock cutoff,
 * reentry policies, lifecycle guards, and input arbitration.
 */
public final class ScriptScheduler {
    private static final int ROUND_ROBIN_QUANTUM = 10;

    private final IMcBridge bridge;
    private ExecutionConfig executionConfig;
    private LifecycleConfig lifecycleConfig;
    private final LongSupplier nanoClock;
    private final InputArbitrator inputArbitrator = new InputArbitrator();

    private ScriptIr script;
    private VariableStore variableStore;
    private boolean hasConditionTriggers;
    private final List<CoroutineThread> threads = new ArrayList<CoroutineThread>();
    private final Map<String, Boolean> previousConditionStates = new HashMap<String, Boolean>();
    private final List<String> pendingBroadcasts = new ArrayList<String>();
    private long tickCount;
    private long nextInstanceSeq;

    public ScriptScheduler(IMcBridge bridge) {
        this(bridge, ExecutionConfig.defaults(), LifecycleConfig.defaults(), System::nanoTime);
    }

    public ScriptScheduler(
            IMcBridge bridge,
            ExecutionConfig executionConfig,
            LifecycleConfig lifecycleConfig
    ) {
        this(bridge, executionConfig, lifecycleConfig, System::nanoTime);
    }

    public ScriptScheduler(
            IMcBridge bridge,
            ExecutionConfig executionConfig,
            LifecycleConfig lifecycleConfig,
            LongSupplier nanoClock
    ) {
        if (bridge == null) {
            throw new IllegalArgumentException("IMcBridge cannot be null");
        }
        this.bridge = bridge;
        this.executionConfig = executionConfig == null ? ExecutionConfig.defaults() : executionConfig;
        this.lifecycleConfig = lifecycleConfig == null ? LifecycleConfig.defaults() : lifecycleConfig;
        this.nanoClock = nanoClock == null ? System::nanoTime : nanoClock;
    }

    public void loadScript(ScriptIr newScript) {
        threads.clear();
        previousConditionStates.clear();
        pendingBroadcasts.clear();
        inputArbitrator.releaseAll(bridge);
        this.script = newScript;
        if (newScript == null) {
            this.variableStore = new VariableStore(null);
            this.hasConditionTriggers = false;
            return;
        }
        this.variableStore = new VariableStore(newScript.getVariables());
        this.hasConditionTriggers = false;
        for (ThreadDef def : newScript.getThreads()) {
            if (def.getOnStart().getTriggerType() == TriggerType.ON_CONDITION) {
                this.hasConditionTriggers = true;
            } else if (def.getOnStart().getTriggerType() == TriggerType.ON_SCRIPT_LOAD) {
                triggerThread(def);
            }
        }
    }

    public void onHotkeyPressed(String hotkey) {
        if (script == null || hotkey == null) {
            return;
        }
        for (ThreadDef def : script.getThreads()) {
            if (def.getOnStart().getTriggerType() == TriggerType.HOTKEY
                    && hotkey.equals(def.getOnStart().getHotkey())) {
                triggerThread(def);
            }
        }
    }

    public void broadcastMessage(String message) {
        if (script == null || message == null) {
            return;
        }
        for (ThreadDef def : script.getThreads()) {
            if (def.getOnStart().getTriggerType() == TriggerType.ON_MESSAGE
                    && message.equals(def.getOnStart().getMessageName())) {
                triggerThread(def);
            }
        }
    }

    public void emergencyStop() {
        threads.clear();
        pendingBroadcasts.clear();
        inputArbitrator.releaseAll(bridge);
        bridge.showClientLog("Emergency Kill Switch activated: all threads stopped.", LogLevel.WARN);
    }

    public void onWorldLeaveOrDeath() {
        if (lifecycleConfig.isStopOnWorldChangeOrDeath()) {
            threads.clear();
            pendingBroadcasts.clear();
            inputArbitrator.releaseAll(bridge);
        }
    }

    public TickMetrics tick() {
        tickCount++;
        long tickStartNanos = nanoClock.getAsLong();

        if (script == null) {
            inputArbitrator.releaseAll(bridge);
            return new TickMetrics(tickCount, 0, nanoClock.getAsLong() - tickStartNanos, false, false, 0, 0, 0, false);
        }

        // Check lifecycle pause policies.
        boolean pauseAll = false;
        boolean suppressWorldInputs = false;

        if (!bridge.isWindowFocused()) {
            switch (lifecycleConfig.getUnfocusedBehavior()) {
                case PAUSE:
                    pauseAll = true;
                    break;
                case PAUSE_WORLD_INPUTS:
                    suppressWorldInputs = true;
                    break;
                case CONTINUE:
                    break;
            }
        }
        if (bridge.isGuiOpen()) {
            switch (lifecycleConfig.getGuiOpenBehavior()) {
                case PAUSE_ALL:
                    pauseAll = true;
                    break;
                case PAUSE_WORLD_INPUTS:
                    suppressWorldInputs = true;
                    break;
                case CONTINUE:
                    break;
            }
        }

        if (pauseAll) {
            inputArbitrator.releaseAll(bridge);
            return buildMetrics(0, nanoClock.getAsLong() - tickStartNanos, false, false, true);
        }

        // Evaluate ON_CONDITION rising edges (false -> true).
        if (hasConditionTriggers) {
            evaluateConditionTriggers();
        }

        inputArbitrator.beginTick();

        CoroutineThread.StepContext ctx = new CoroutineThread.StepContext(
                script,
                bridge,
                variableStore,
                inputArbitrator,
                executionConfig,
                new CoroutineThread.BroadcastSink() {
                    @Override
                    public void emit(String message) {
                        if (message != null) {
                            pendingBroadcasts.add(message);
                        }
                    }
                },
                tickCount,
                tickStartNanos,
                nanoClock,
                0,
                executionConfig.getGasBudgetPerTick()
        );

        // Prepare runnable threads sorted by priority descending.
        List<CoroutineThread> runnable = new ArrayList<CoroutineThread>();
        for (CoroutineThread thread : threads) {
            if (thread.isAlive()) {
                thread.beginTick();
                runnable.add(thread);
            }
        }
        Collections.sort(runnable, new Comparator<CoroutineThread>() {
            @Override
            public int compare(CoroutineThread a, CoroutineThread b) {
                return Integer.compare(b.getPriority(), a.getPriority());
            }
        });

        // Fair round-robin stepping within priority order, bounded by gas & 1.5ms cutoff.
        while (!runnable.isEmpty()
                && ctx.tickGasUsed < ctx.tickGasLimit
                && (nanoClock.getAsLong() - tickStartNanos) < executionConfig.getMaxTickDurationNanos()) {
            Iterator<CoroutineThread> it = runnable.iterator();
            while (it.hasNext()) {
                if (ctx.tickGasUsed >= ctx.tickGasLimit) {
                    ctx.hitGasLimit = true;
                    break;
                }
                if ((nanoClock.getAsLong() - tickStartNanos) >= executionConfig.getMaxTickDurationNanos()) {
                    ctx.hitTimeLimit = true;
                    break;
                }
                CoroutineThread thread = it.next();
                int remainingGlobal = ctx.tickGasLimit - ctx.tickGasUsed;
                int quantum = Math.min(ROUND_ROBIN_QUANTUM, Math.max(1, remainingGlobal));
                boolean finishedForTick = thread.runSlice(ctx, quantum);
                if (finishedForTick) {
                    it.remove();
                }
            }
        }

        // Dispatch any BROADCAST messages emitted during this tick.
        if (!pendingBroadcasts.isEmpty()) {
            List<String> toDispatch = new ArrayList<String>(pendingBroadcasts);
            pendingBroadcasts.clear();
            for (String msg : toDispatch) {
                broadcastMessage(msg);
            }
        }

        // Remove cleanly STOPPED threads; retain ERROR threads in snapshots for HUD visibility.
        Iterator<CoroutineThread> cleanupIt = threads.iterator();
        while (cleanupIt.hasNext()) {
            if (cleanupIt.next().getState() == ThreadState.STOPPED) {
                cleanupIt.remove();
            }
        }

        inputArbitrator.commitTick(bridge, suppressWorldInputs);
        long duration = nanoClock.getAsLong() - tickStartNanos;
        return buildMetrics(ctx.tickGasUsed, duration, ctx.hitGasLimit, ctx.hitTimeLimit, false);
    }

    private void evaluateConditionTriggers() {
        CoroutineThread.StepContext evalCtx = new CoroutineThread.StepContext(
                script,
                bridge,
                variableStore,
                inputArbitrator,
                executionConfig,
                new CoroutineThread.BroadcastSink() {
                    @Override
                    public void emit(String message) {
                    }
                },
                tickCount,
                nanoClock.getAsLong(),
                nanoClock,
                0,
                executionConfig.getGasBudgetPerTick()
        );
        for (ThreadDef def : script.getThreads()) {
            if (def.getOnStart().getTriggerType() != TriggerType.ON_CONDITION) {
                continue;
            }
            boolean current = evaluateTriggerCondition(def.getOnStart().getCondition(), evalCtx);
            Boolean prev = previousConditionStates.get(def.getId());
            boolean wasTrue = prev != null && prev.booleanValue();
            previousConditionStates.put(def.getId(), Boolean.valueOf(current));
            if (current && !wasTrue) {
                triggerThread(def);
            }
        }
    }

    private boolean evaluateTriggerCondition(ExprNode cond, CoroutineThread.StepContext ctx) {
        if (cond == null) {
            return false;
        }
        return CoroutineThread.evaluateGlobalExpr(cond, ctx).asBoolean();
    }

    private void triggerThread(ThreadDef def) {
        List<CoroutineThread> existing = findThreadsForDef(def.getId());
        ReentryPolicy policy = def.getOnStart().getReentryPolicy();

        if (!existing.isEmpty()) {
            switch (policy) {
                case TOGGLE:
                    for (CoroutineThread t : existing) {
                        t.stop();
                    }
                    threads.removeAll(existing);
                    return;
                case RESTART:
                    for (CoroutineThread t : existing) {
                        t.stop();
                    }
                    threads.removeAll(existing);
                    spawnInstance(def);
                    return;
                case IGNORE:
                    boolean anyAlive = false;
                    for (CoroutineThread t : existing) {
                        if (t.isAlive()) {
                            anyAlive = true;
                            break;
                        }
                    }
                    if (anyAlive) {
                        return;
                    }
                    threads.removeAll(existing);
                    spawnInstance(def);
                    return;
                case PARALLEL:
                    if (existing.size() >= executionConfig.getMaxParallelInstancesPerThread()) {
                        bridge.showClientLog(
                                "Max parallel instances reached for thread '" + def.getId() + "'",
                                LogLevel.WARN
                        );
                        return;
                    }
                    spawnInstance(def);
                    return;
            }
        } else {
            spawnInstance(def);
        }
    }

    private void spawnInstance(ThreadDef def) {
        String instanceId = def.getId() + "#" + (++nextInstanceSeq);
        threads.add(new CoroutineThread(instanceId, def));
    }

    private List<CoroutineThread> findThreadsForDef(String threadDefId) {
        List<CoroutineThread> found = new ArrayList<CoroutineThread>();
        for (CoroutineThread thread : threads) {
            if (thread.getThreadDef().getId().equals(threadDefId)) {
                found.add(thread);
            }
        }
        return found;
    }

    private TickMetrics buildMetrics(
            int gasUsed,
            long durationNanos,
            boolean hitGasLimit,
            boolean hitTimeLimit,
            boolean pausedByLifecycle
    ) {
        int active = 0;
        int waitingItem = 0;
        int error = 0;
        for (CoroutineThread t : threads) {
            ThreadState s = t.getState();
            if (s == ThreadState.ERROR) {
                error++;
            } else if (s != ThreadState.STOPPED) {
                active++;
                if (s == ThreadState.WAITING_ITEM) {
                    waitingItem++;
                }
            }
        }
        return new TickMetrics(tickCount, gasUsed, durationNanos, hitGasLimit, hitTimeLimit, active, waitingItem, error, pausedByLifecycle);
    }

    public InputArbitrator getInputArbitrator() {
        return inputArbitrator;
    }

    public VariableStore getVariableStore() {
        return variableStore;
    }

    public List<ThreadSnapshot> getThreadSnapshots() {
        List<ThreadSnapshot> snapshots = new ArrayList<ThreadSnapshot>(threads.size());
        for (CoroutineThread thread : threads) {
            snapshots.add(thread.snapshot());
        }
        return Collections.unmodifiableList(snapshots);
    }

    public long getTickCount() {
        return tickCount;
    }

    public ExecutionConfig getExecutionConfig() {
        return executionConfig;
    }

    public void setExecutionConfig(ExecutionConfig executionConfig) {
        this.executionConfig = executionConfig == null ? ExecutionConfig.defaults() : executionConfig;
    }

    public LifecycleConfig getLifecycleConfig() {
        return lifecycleConfig;
    }

    public void setLifecycleConfig(LifecycleConfig lifecycleConfig) {
        this.lifecycleConfig = lifecycleConfig == null ? LifecycleConfig.defaults() : lifecycleConfig;
    }
}
