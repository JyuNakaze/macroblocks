package com.macroblocks.uicore.model;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.OnStartConfig;
import com.macroblocks.core.ir.ReentryPolicy;
import com.macroblocks.core.ir.ThreadDef;
import com.macroblocks.core.runtime.ScriptScheduler;
import com.macroblocks.core.ir.TriggerType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Mutable Hat-block thread placed on the editor canvas.
 */
public final class EditorThread {
    private static final AtomicInteger THREAD_SEQ = new AtomicInteger(1);

    private double x;
    private double y;
    private String id;
    private String name;
    private TriggerType triggerType;
    private String hotkey;
    private String messageName;
    private EditorExpr condition;
    private ReentryPolicy reentryPolicy;
    private int priority;
    private final List<EditorBlock> body = new ArrayList<EditorBlock>();

    public EditorThread(double x, double y, String id, String name, TriggerType triggerType) {
        this.x = x;
        this.y = y;
        this.id = (id == null || id.trim().isEmpty()) ? nextId() : id;
        this.name = (name == null || name.trim().isEmpty()) ? this.id : name;
        this.triggerType = triggerType == null ? TriggerType.HOTKEY : triggerType;
        this.hotkey = "G";
        this.messageName = "event";
        this.condition = EditorExpr.bool(false);
        this.reentryPolicy = ReentryPolicy.TOGGLE;
        this.priority = 0;
    }

    public static String nextId() {
        return "thread_" + THREAD_SEQ.incrementAndGet();
    }

    public static EditorThread fromThreadDef(ThreadDef def, double x, double y) {
        OnStartConfig onStart = def.getOnStart();
        EditorThread t = new EditorThread(x, y, def.getId(), def.getName(), onStart.getTriggerType());
        t.hotkey = onStart.getHotkey() != null
                ? ScriptScheduler.normalizeLegacyMcKey(onStart.getHotkey())
                : "G";
        t.messageName = onStart.getMessageName() != null ? onStart.getMessageName() : "event";
        t.condition = onStart.getCondition() != null
                ? EditorExpr.fromExprNode(onStart.getCondition())
                : EditorExpr.bool(false);
        t.reentryPolicy = onStart.getReentryPolicy();
        t.priority = onStart.getPriority();
        t.body.addAll(EditorBlock.fromBlockNodeList(def.getBody()));
        return t;
    }

    public ThreadDef toThreadDef() {
        String resolvedHotkey = triggerType == TriggerType.HOTKEY
                ? (hotkey == null || hotkey.trim().isEmpty() ? "G" : hotkey)
                : null;
        String resolvedMessage = triggerType == TriggerType.ON_MESSAGE
                ? (messageName == null || messageName.trim().isEmpty() ? "event" : messageName)
                : null;
        com.macroblocks.core.ir.ExprNode resolvedCondition = triggerType == TriggerType.ON_CONDITION
                ? (condition != null ? condition.toExprNode() : EditorExpr.bool(false).toExprNode())
                : null;
        OnStartConfig config = new OnStartConfig(
                triggerType,
                resolvedHotkey,
                resolvedMessage,
                resolvedCondition,
                reentryPolicy,
                priority
        );
        List<BlockNode> bodyNodes = new ArrayList<BlockNode>(body.size());
        for (EditorBlock block : body) {
            bodyNodes.add(block.toBlockNode());
        }
        return new ThreadDef(id, name, config, bodyNodes);
    }

    public EditorThread deepCopy(boolean regenerateIds) {
        EditorThread copy = new EditorThread(x, y, regenerateIds ? nextId() : id, name, triggerType);
        copy.hotkey = hotkey;
        copy.messageName = messageName;
        copy.condition = condition != null ? condition.deepCopy() : null;
        copy.reentryPolicy = reentryPolicy;
        copy.priority = priority;
        for (EditorBlock b : body) {
            copy.body.add(b.deepCopy(regenerateIds));
        }
        return copy;
    }

    public double getX() {
        return x;
    }

    public void setX(double x) {
        this.x = x;
    }

    public double getY() {
        return y;
    }

    public void setY(double y) {
        this.y = y;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public TriggerType getTriggerType() {
        return triggerType;
    }

    public void setTriggerType(TriggerType triggerType) {
        this.triggerType = triggerType;
    }

    public String getHotkey() {
        return hotkey;
    }

    public void setHotkey(String hotkey) {
        this.hotkey = hotkey;
    }

    public String getMessageName() {
        return messageName;
    }

    public void setMessageName(String messageName) {
        this.messageName = messageName;
    }

    public EditorExpr getCondition() {
        return condition;
    }

    public void setCondition(EditorExpr condition) {
        this.condition = condition;
    }

    public ReentryPolicy getReentryPolicy() {
        return reentryPolicy;
    }

    public void setReentryPolicy(ReentryPolicy reentryPolicy) {
        this.reentryPolicy = reentryPolicy;
    }

    public int getPriority() {
        return priority;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public List<EditorBlock> getBody() {
        return body;
    }
}
