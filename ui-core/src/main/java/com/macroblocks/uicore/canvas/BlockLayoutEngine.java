package com.macroblocks.uicore.canvas;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.ReentryPolicy;
import com.macroblocks.core.ir.TriggerType;
import com.macroblocks.uicore.model.EditorBlock;
import com.macroblocks.uicore.model.EditorDocument;
import com.macroblocks.uicore.model.EditorExpr;
import com.macroblocks.uicore.model.EditorThread;
import com.macroblocks.uicore.model.FloatingExpr;
import com.macroblocks.uicore.model.FloatingStack;
import com.macroblocks.uicore.render.BlockShapeRenderer;
import com.macroblocks.uicore.render.IRenderContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Computes exact world-space geometry for Hat, Statement, C-block, recursive Expression pills/diamonds,
 * floating commented stacks, inline parameter slots, and typed drag-and-snap drop targets.
 */
public final class BlockLayoutEngine {
    public static final int HAT_CAP_HEIGHT = 6;
    public static final int HAT_HEADER_HEIGHT = 21;
    public static final int BLOCK_ROW_HEIGHT = 21;
    public static final int EXPR_BASE_HEIGHT = 15;
    public static final int EXPR_PAD_Y = 2;
    public static final int BLOCK_PAD_Y = 3;
    public static final int C_SPINE_WIDTH = 12;
    public static final int C_ELSE_HEIGHT = 18;
    public static final int C_FOOTER_HEIGHT = 10;
    public static final int BLOCK_GAP = 0;
    public static final int EMPTY_C_BODY_HEIGHT = 18;
    public static final int BLOCK_PAD_X = 8;
    public static final int BLOCK_ITEM_GAP = 5;
    public static final int MIN_BLOCK_WIDTH = 52;
    public static final int MIN_C_BLOCK_WIDTH = 64;
    public static final int MIN_HAT_WIDTH = 120;
    public static final int MIN_PROTOTYPE_WIDTH = MIN_BLOCK_WIDTH;
    public static final int EMPTY_SLOT_FILL = 0xFF1A1E24;
    public static final int EMPTY_SLOT_BORDER = 0xFF0E1116;

    public static final class LiveEditOverlay {
        public final EditorExpr targetExpr;
        public final EditorThread targetThread;
        public final EditorBlock targetBlock;
        public final EditorExpr targetParentExpr;
        public final int targetSlotIndex;
        public final String liveText;
        public final int cursor;
        public final boolean selectAllPending;
        public final boolean invalidInput;

        public LiveEditOverlay(
                EditorExpr targetExpr,
                EditorThread targetThread,
                EditorBlock targetBlock,
                EditorExpr targetParentExpr,
                int targetSlotIndex,
                String liveText,
                int cursor,
                boolean selectAllPending,
                boolean invalidInput
        ) {
            this.targetExpr = targetExpr;
            this.targetThread = targetThread;
            this.targetBlock = targetBlock;
            this.targetParentExpr = targetParentExpr;
            this.targetSlotIndex = targetSlotIndex;
            this.liveText = liveText == null ? "" : liveText;
            this.cursor = cursor;
            this.selectAllPending = selectAllPending;
            this.invalidInput = invalidInput;
        }

        boolean matchesSlot(EditorThread thread, EditorBlock block, EditorExpr parentExpr, int slotIndex) {
            return targetExpr == null
                    && targetSlotIndex >= 0
                    && slotIndex == targetSlotIndex
                    && thread == targetThread
                    && block == targetBlock
                    && parentExpr == targetParentExpr;
        }
    }

    public static final class DragInsertPreview {
        public final List<EditorBlock> targetList;
        public final int insertIndex;
        public final int gapHeight;

        public DragInsertPreview(List<EditorBlock> targetList, int insertIndex, int gapHeight) {
            this.targetList = targetList;
            this.insertIndex = insertIndex;
            this.gapHeight = gapHeight;
        }
    }

    private LiveEditOverlay activeLiveEdit;
    private DragInsertPreview activeInsertPreview;
    private Rect activeLiveEditBounds;
    private boolean editingNextEmptyExpr;

    public static final class TextSegment {
        public final int x;
        public final int y;
        public final String text;
        public final int color;

        public TextSegment(int x, int y, String text, int color) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.color = color;
        }
    }

    public static final class ExprLayout {
        public final EditorExpr expr;
        public final Rect bounds;
        public final ParamSlot.SlotShape shape;
        public final int fillColor;
        public final int borderColor;
        public final List<TextSegment> labels;
        public final List<ExprLayout> childExprs;
        public final List<ParamSlot> ownSlots;
        public boolean editingLive;
        public String editText;
        public int editCursor;
        public boolean editSelectAll;
        public boolean editInvalid;
        public int editTextX;
        public int editTextY;

        public ExprLayout(
                EditorExpr expr,
                Rect bounds,
                ParamSlot.SlotShape shape,
                int fillColor,
                int borderColor,
                List<TextSegment> labels,
                List<ExprLayout> childExprs,
                List<ParamSlot> ownSlots
        ) {
            this.expr = expr;
            this.bounds = bounds;
            this.shape = shape;
            this.fillColor = fillColor;
            this.borderColor = borderColor;
            this.labels = labels;
            this.childExprs = childExprs;
            this.ownSlots = ownSlots;
        }
    }

    public static final class BlockLayout {
        public final EditorThread ownerThread;
        public final FloatingStack ownerFloatingStack;
        public final List<EditorBlock> parentList;
        public final int indexInParent;
        public final EditorBlock block;
        public final Rect headerBounds;
        public final Rect totalBounds;
        public final Rect elseBarBounds;
        public final Rect footerBounds;
        public final List<TextSegment> labels;
        public final List<ParamSlot> paramSlots;
        public final List<ExprLayout> exprLayouts;

        public BlockLayout(
                EditorThread ownerThread,
                List<EditorBlock> parentList,
                int indexInParent,
                EditorBlock block,
                Rect headerBounds,
                Rect totalBounds,
                Rect elseBarBounds,
                Rect footerBounds,
                List<TextSegment> labels,
                List<ParamSlot> paramSlots
        ) {
            this(
                    ownerThread,
                    null,
                    parentList,
                    indexInParent,
                    block,
                    headerBounds,
                    totalBounds,
                    elseBarBounds,
                    footerBounds,
                    labels,
                    paramSlots,
                    Collections.<ExprLayout>emptyList()
            );
        }

        public BlockLayout(
                EditorThread ownerThread,
                FloatingStack ownerFloatingStack,
                List<EditorBlock> parentList,
                int indexInParent,
                EditorBlock block,
                Rect headerBounds,
                Rect totalBounds,
                Rect elseBarBounds,
                Rect footerBounds,
                List<TextSegment> labels,
                List<ParamSlot> paramSlots,
                List<ExprLayout> exprLayouts
        ) {
            this.ownerThread = ownerThread;
            this.ownerFloatingStack = ownerFloatingStack;
            this.parentList = parentList;
            this.indexInParent = indexInParent;
            this.block = block;
            this.headerBounds = headerBounds;
            this.totalBounds = totalBounds;
            this.elseBarBounds = elseBarBounds;
            this.footerBounds = footerBounds;
            this.labels = labels;
            this.paramSlots = paramSlots;
            this.exprLayouts = exprLayouts;
        }
    }

    public static final class ThreadLayout {
        public final EditorThread thread;
        public final Rect hatCapBounds;
        public final Rect hatHeaderBounds;
        public final List<TextSegment> labels;
        public final List<ParamSlot> paramSlots;
        public final List<ExprLayout> exprLayouts;
        public final List<BlockLayout> blocks;

        public ThreadLayout(
                EditorThread thread,
                Rect hatCapBounds,
                Rect hatHeaderBounds,
                List<TextSegment> labels,
                List<ParamSlot> paramSlots,
                List<BlockLayout> blocks
        ) {
            this(
                    thread,
                    hatCapBounds,
                    hatHeaderBounds,
                    labels,
                    paramSlots,
                    Collections.<ExprLayout>emptyList(),
                    blocks
            );
        }

        public ThreadLayout(
                EditorThread thread,
                Rect hatCapBounds,
                Rect hatHeaderBounds,
                List<TextSegment> labels,
                List<ParamSlot> paramSlots,
                List<ExprLayout> exprLayouts,
                List<BlockLayout> blocks
        ) {
            this.thread = thread;
            this.hatCapBounds = hatCapBounds;
            this.hatHeaderBounds = hatHeaderBounds;
            this.labels = labels;
            this.paramSlots = paramSlots;
            this.exprLayouts = exprLayouts;
            this.blocks = blocks;
        }
    }

    public static final class FloatingStackLayout {
        public final FloatingStack stack;
        public final Rect totalBounds;
        public final List<BlockLayout> blocks;

        public FloatingStackLayout(FloatingStack stack, Rect totalBounds, List<BlockLayout> blocks) {
            this.stack = stack;
            this.totalBounds = totalBounds;
            this.blocks = blocks;
        }
    }

    public static final class FloatingExprLayout {
        public final FloatingExpr floatingExpr;
        public final ExprLayout exprLayout;

        public FloatingExprLayout(FloatingExpr floatingExpr, ExprLayout exprLayout) {
            this.floatingExpr = floatingExpr;
            this.exprLayout = exprLayout;
        }
    }

    public static final class LayoutSnapshot {
        public final List<ThreadLayout> threads;
        public final List<FloatingStackLayout> floatingStacks;
        public final List<FloatingExprLayout> floatingExprs;
        public final List<ParamSlot> allParamSlots;
        public final List<SnapTarget> statementSnapTargets;
        public final List<SnapTarget> exprSnapTargets;
        public final Rect liveEditBounds;

        public LayoutSnapshot(
                List<ThreadLayout> threads,
                List<ParamSlot> allParamSlots,
                List<SnapTarget> statementSnapTargets,
                List<SnapTarget> exprSnapTargets
        ) {
            this(
                    threads,
                    Collections.<FloatingStackLayout>emptyList(),
                    Collections.<FloatingExprLayout>emptyList(),
                    allParamSlots,
                    statementSnapTargets,
                    exprSnapTargets
            );
        }

        public LayoutSnapshot(
                List<ThreadLayout> threads,
                List<FloatingStackLayout> floatingStacks,
                List<ParamSlot> allParamSlots,
                List<SnapTarget> statementSnapTargets,
                List<SnapTarget> exprSnapTargets
        ) {
            this(
                    threads,
                    floatingStacks,
                    Collections.<FloatingExprLayout>emptyList(),
                    allParamSlots,
                    statementSnapTargets,
                    exprSnapTargets
            );
        }

        public LayoutSnapshot(
                List<ThreadLayout> threads,
                List<FloatingStackLayout> floatingStacks,
                List<FloatingExprLayout> floatingExprs,
                List<ParamSlot> allParamSlots,
                List<SnapTarget> statementSnapTargets,
                List<SnapTarget> exprSnapTargets
        ) {
            this(threads, floatingStacks, floatingExprs, allParamSlots, statementSnapTargets, exprSnapTargets, null);
        }

        public LayoutSnapshot(
                List<ThreadLayout> threads,
                List<FloatingStackLayout> floatingStacks,
                List<FloatingExprLayout> floatingExprs,
                List<ParamSlot> allParamSlots,
                List<SnapTarget> statementSnapTargets,
                List<SnapTarget> exprSnapTargets,
                Rect liveEditBounds
        ) {
            this.threads = Collections.unmodifiableList(threads);
            this.floatingStacks = Collections.unmodifiableList(floatingStacks);
            this.floatingExprs = Collections.unmodifiableList(floatingExprs);
            this.allParamSlots = Collections.unmodifiableList(allParamSlots);
            this.statementSnapTargets = Collections.unmodifiableList(statementSnapTargets);
            this.exprSnapTargets = Collections.unmodifiableList(exprSnapTargets);
            this.liveEditBounds = liveEditBounds;
        }

        public Rect getContentBounds() {
            if (threads.isEmpty() && floatingStacks.isEmpty() && floatingExprs.isEmpty()) {
                return null;
            }
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            for (ThreadLayout tl : threads) {
                minX = Math.min(minX, tl.hatCapBounds.x);
                minY = Math.min(minY, tl.hatCapBounds.y);
                maxX = Math.max(maxX, tl.hatHeaderBounds.right());
                maxY = Math.max(maxY, tl.hatHeaderBounds.bottom());
                for (BlockLayout bl : tl.blocks) {
                    minX = Math.min(minX, bl.totalBounds.x);
                    minY = Math.min(minY, bl.totalBounds.y);
                    maxX = Math.max(maxX, bl.totalBounds.right());
                    maxY = Math.max(maxY, bl.totalBounds.bottom());
                }
            }
            for (FloatingStackLayout fl : floatingStacks) {
                if (fl.totalBounds != null) {
                    minX = Math.min(minX, fl.totalBounds.x);
                    minY = Math.min(minY, fl.totalBounds.y);
                    maxX = Math.max(maxX, fl.totalBounds.right());
                    maxY = Math.max(maxY, fl.totalBounds.bottom());
                }
            }
            for (FloatingExprLayout fel : floatingExprs) {
                if (fel.exprLayout != null) {
                    minX = Math.min(minX, fel.exprLayout.bounds.x);
                    minY = Math.min(minY, fel.exprLayout.bounds.y);
                    maxX = Math.max(maxX, fel.exprLayout.bounds.right());
                    maxY = Math.max(maxY, fel.exprLayout.bounds.bottom());
                }
            }
            if (minX > maxX || minY > maxY) {
                return null;
            }
            return new Rect(minX, minY, maxX - minX, maxY - minY);
        }
    }

    private static final class RowItemSpec {
        enum ItemType { LABEL, TEXT, CYCLE, EXPR }

        final ItemType type;
        final String text;
        final int color;
        final ParamSlot.ParamKind paramKind;
        final ParamSlot.SlotShape slotShape;
        final ParamSlot.StringGetter stringGetter;
        final ParamSlot.StringSetter stringSetter;
        final ParamSlot.ActionCallback action;
        final ParamSlot.ExprGetter exprGetter;
        final ParamSlot.ExprSetter exprSetter;

        private RowItemSpec(
                ItemType type,
                String text,
                int color,
                ParamSlot.ParamKind paramKind,
                ParamSlot.SlotShape slotShape,
                ParamSlot.StringGetter stringGetter,
                ParamSlot.StringSetter stringSetter,
                ParamSlot.ActionCallback action,
                ParamSlot.ExprGetter exprGetter,
                ParamSlot.ExprSetter exprSetter
        ) {
            this.type = type;
            this.text = text;
            this.color = color;
            this.paramKind = paramKind;
            this.slotShape = slotShape;
            this.stringGetter = stringGetter;
            this.stringSetter = stringSetter;
            this.action = action;
            this.exprGetter = exprGetter;
            this.exprSetter = exprSetter;
        }
    }

    private final class RowBuilder {
        final IRenderContext rc;
        final EditorThread ownerThread;
        final EditorBlock ownerBlock;
        final int startX;
        final int minRowH;
        final int minWidth;
        final boolean registerNestedExprSlots;
        final List<RowItemSpec> items = new ArrayList<RowItemSpec>();
        final List<TextSegment> labels = new ArrayList<TextSegment>();
        final List<ParamSlot> slots = new ArrayList<ParamSlot>();
        final List<ExprLayout> exprLayouts = new ArrayList<ExprLayout>();
        int finalRowH;
        int finalWidth;

        RowBuilder(
                IRenderContext rc,
                EditorThread ownerThread,
                EditorBlock ownerBlock,
                int startX,
                int minRowH,
                int minWidth,
                boolean registerNestedExprSlots
        ) {
            this.rc = rc;
            this.ownerThread = ownerThread;
            this.ownerBlock = ownerBlock;
            this.startX = startX;
            this.minRowH = minRowH;
            this.minWidth = minWidth;
            this.registerNestedExprSlots = registerNestedExprSlots;
        }

        void addLabel(String text, int color) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.LABEL,
                    text,
                    color,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null
            ));
        }

        void addTextChip(
                ParamSlot.ParamKind kind,
                ParamSlot.StringGetter getter,
                ParamSlot.StringSetter setter
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.TEXT,
                    null,
                    0,
                    kind,
                    ParamSlot.SlotShape.RECT,
                    getter,
                    setter,
                    null,
                    null,
                    null
            ));
        }

        void addVarChip(
                final boolean listOnly,
                ParamSlot.StringGetter getter,
                ParamSlot.StringSetter setter
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.TEXT,
                    listOnly ? "list" : "var",
                    0,
                    ParamSlot.ParamKind.VAR_SLOT,
                    ParamSlot.SlotShape.CAPSULE,
                    getter,
                    setter,
                    null,
                    null,
                    null
            ));
        }

        void addLocalVarSourceChip(
                ParamSlot.StringGetter getter,
                ParamSlot.StringSetter setter
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.TEXT,
                    "local",
                    0,
                    ParamSlot.ParamKind.LOCAL_VAR_SOURCE,
                    ParamSlot.SlotShape.CAPSULE,
                    getter,
                    setter,
                    null,
                    null,
                    null
            ));
        }

        void addCycleChip(
                ParamSlot.StringGetter getter,
                ParamSlot.ActionCallback onCycle
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.CYCLE,
                    null,
                    0,
                    ParamSlot.ParamKind.ENUM_CYCLE,
                    ParamSlot.SlotShape.RECT,
                    getter,
                    null,
                    onCycle,
                    null,
                    null
            ));
        }

        void addBoolChip(
                ParamSlot.StringGetter getter,
                ParamSlot.ActionCallback onToggle
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.CYCLE,
                    null,
                    0,
                    ParamSlot.ParamKind.BOOL_TOGGLE,
                    ParamSlot.SlotShape.RECT,
                    getter,
                    null,
                    onToggle,
                    null,
                    null
            ));
        }

        void addExprChip(
                ParamSlot.SlotShape expectedShape,
                ParamSlot.ExprGetter getter,
                ParamSlot.ExprSetter setter
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.EXPR,
                    null,
                    0,
                    ParamSlot.ParamKind.EXPR_SLOT,
                    expectedShape,
                    null,
                    null,
                    null,
                    getter,
                    setter
            ));
        }

        void layoutAt(int rowY, List<ParamSlot> extraSlots, List<SnapTarget> extraExprSnaps) {
            int maxItemH = EXPR_BASE_HEIGHT;
            for (RowItemSpec item : items) {
                if (item.type == RowItemSpec.ItemType.EXPR) {
                    EditorExpr expr = item.exprGetter.get();
                    int eh = computeExprHeight(expr);
                    if (eh > maxItemH) {
                        maxItemH = eh;
                    }
                }
            }
            finalRowH = Math.max(minRowH, maxItemH + BLOCK_PAD_Y * 2);
            int textY = BlockShapeRenderer.centerTextY(rowY, finalRowH, rc);
            int cursorX = startX + BLOCK_PAD_X;
            int rowSlotIndex = 0;

            for (RowItemSpec item : items) {
                if (item.type == RowItemSpec.ItemType.LABEL) {
                    labels.add(new TextSegment(cursorX, textY, item.text, item.color));
                    cursorX += rc.measureTextWidth(item.text) + BLOCK_ITEM_GAP;
                } else if (item.type == RowItemSpec.ItemType.TEXT) {
                    int mySlotIndex = rowSlotIndex++;
                    boolean editingThisSlot = registerNestedExprSlots
                            && activeLiveEdit != null
                            && activeLiveEdit.matchesSlot(ownerThread, ownerBlock, null, mySlotIndex);
                    String raw = item.stringGetter.get();
                    String display = editingThisSlot
                            ? activeLiveEdit.liveText
                            : ((raw == null || raw.isEmpty()) ? "" : raw);
                    int extraPad = (item.paramKind == ParamSlot.ParamKind.VAR_SLOT
                            || item.paramKind == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) ? 14 : 10;
                    int minChipW = item.paramKind == ParamSlot.ParamKind.VAR_SLOT
                            ? 28
                            : (item.paramKind == ParamSlot.ParamKind.LOCAL_VAR_SOURCE ? 22 : 26);
                    int w = Math.max(minChipW, rc.measureTextWidth(display) + extraPad);
                    int h = EXPR_BASE_HEIGHT;
                    int chipY = rowY + (finalRowH - h) / 2;
                    Rect rect = new Rect(cursorX, chipY, w, h);
                    if (editingThisSlot) {
                        activeLiveEditBounds = rect;
                    }
                    boolean listOnly = item.paramKind == ParamSlot.ParamKind.VAR_SLOT && "list".equals(item.text);
                    slots.add(new ParamSlot(
                            rect,
                            item.paramKind,
                            item.slotShape,
                            false,
                            listOnly,
                            ownerThread,
                            ownerBlock,
                            null,
                            mySlotIndex,
                            editingThisSlot,
                            item.stringGetter,
                            item.stringSetter,
                            null,
                            null,
                            null
                    ));
                    cursorX += w + BLOCK_ITEM_GAP;
                } else if (item.type == RowItemSpec.ItemType.CYCLE) {
                    int mySlotIndex = rowSlotIndex++;
                    String display = item.stringGetter.get();
                    int w = Math.max(30, rc.measureTextWidth(display) + 12);
                    int h = EXPR_BASE_HEIGHT;
                    int chipY = rowY + (finalRowH - h) / 2;
                    Rect rect = new Rect(cursorX, chipY, w, h);
                    slots.add(new ParamSlot(
                            rect,
                            item.paramKind,
                            ParamSlot.SlotShape.RECT,
                            false,
                            false,
                            ownerThread,
                            ownerBlock,
                            null,
                            mySlotIndex,
                            false,
                            item.stringGetter,
                            null,
                            null,
                            null,
                            item.action
                    ));
                    cursorX += w + BLOCK_ITEM_GAP;
                } else if (item.type == RowItemSpec.ItemType.EXPR) {
                    int mySlotIndex = rowSlotIndex++;
                    EditorExpr expr = item.exprGetter.get();
                    boolean editingEmpty = registerNestedExprSlots
                            && expr == null
                            && activeLiveEdit != null
                            && activeLiveEdit.matchesSlot(ownerThread, ownerBlock, null, mySlotIndex);
                    editingNextEmptyExpr = editingEmpty;
                    int eh = computeExprHeight(expr);
                    int chipY = rowY + (finalRowH - eh) / 2;
                    ExprLayout el = layoutExprNode(
                            expr,
                            item.slotShape,
                            cursorX,
                            chipY,
                            eh,
                            rc,
                            ownerThread,
                            ownerBlock,
                            registerNestedExprSlots ? extraSlots : null,
                            registerNestedExprSlots ? extraExprSnaps : null
                    );
                    editingNextEmptyExpr = false;
                    exprLayouts.add(el);
                    slots.add(new ParamSlot(
                            el.bounds,
                            ParamSlot.ParamKind.EXPR_SLOT,
                            item.slotShape,
                            false,
                            false,
                            ownerThread,
                            ownerBlock,
                            null,
                            mySlotIndex,
                            editingEmpty,
                            null,
                            null,
                            item.exprGetter,
                            item.exprSetter,
                            null
                    ));
                    cursorX += el.bounds.w + BLOCK_ITEM_GAP;
                }
            }
            int contentEnd = items.isEmpty() ? cursorX : (cursorX - BLOCK_ITEM_GAP);
            finalWidth = Math.max(minWidth, (contentEnd - startX) + BLOCK_PAD_X);
        }
    }

    public LayoutSnapshot compute(EditorDocument document, IRenderContext rc) {
        return compute(document, rc, null, null);
    }

    public LayoutSnapshot compute(
            EditorDocument document,
            IRenderContext rc,
            LiveEditOverlay liveEdit,
            DragInsertPreview insertPreview
    ) {
        this.activeLiveEdit = liveEdit;
        this.activeInsertPreview = insertPreview;
        this.activeLiveEditBounds = null;
        this.editingNextEmptyExpr = false;
        try {
            List<ThreadLayout> threadLayouts = new ArrayList<ThreadLayout>();
            List<FloatingStackLayout> floatingLayouts = new ArrayList<FloatingStackLayout>();
            List<FloatingExprLayout> floatingExprLayouts = new ArrayList<FloatingExprLayout>();
            List<ParamSlot> allSlots = new ArrayList<ParamSlot>();
            List<SnapTarget> stmtSnaps = new ArrayList<SnapTarget>();
            List<SnapTarget> exprSnaps = new ArrayList<SnapTarget>();

            if (document != null) {
                for (EditorThread thread : document.getThreads()) {
                    threadLayouts.add(layoutThread(thread, rc, allSlots, stmtSnaps, exprSnaps));
                }
                for (FloatingStack stack : document.getFloatingStacks()) {
                    if (!stack.getBlocks().isEmpty()) {
                        floatingLayouts.add(layoutFloatingStack(stack, rc, allSlots, stmtSnaps, exprSnaps));
                    }
                }
                for (FloatingExpr fe : document.getFloatingExprs()) {
                    if (fe.getExpr() != null) {
                        int fx = (int) Math.round(fe.getX());
                        int fy = (int) Math.round(fe.getY());
                        int fh = computeExprHeight(fe.getExpr());
                        ParamSlot.SlotShape shape = fe.getExpr().isBooleanExpr()
                                ? ParamSlot.SlotShape.DIAMOND
                                : ParamSlot.SlotShape.CAPSULE;
                        ExprLayout el = layoutExprNode(fe.getExpr(), shape, fx, fy, fh, rc, null, null, allSlots, exprSnaps);
                        floatingExprLayouts.add(new FloatingExprLayout(fe, el));
                    }
                }
            }
            return new LayoutSnapshot(
                    threadLayouts,
                    floatingLayouts,
                    floatingExprLayouts,
                    allSlots,
                    stmtSnaps,
                    exprSnaps,
                    activeLiveEditBounds
            );
        } finally {
            this.activeLiveEdit = null;
            this.activeInsertPreview = null;
            this.activeLiveEditBounds = null;
            this.editingNextEmptyExpr = false;
        }
    }

    public ThreadLayout layoutDragThread(EditorThread thread, IRenderContext rc) {
        int headerY = HAT_CAP_HEIGHT;
        RowBuilder row = new RowBuilder(rc, thread, null, 0, HAT_HEADER_HEIGHT, MIN_HAT_WIDTH, false);
        populateThreadRow(row, thread);
        row.layoutAt(headerY, null, null);
        int hatW = Math.max(MIN_HAT_WIDTH, row.finalWidth);
        Rect capBounds = new Rect(0, 0, Math.min(116, Math.max(48, hatW - 24)), HAT_CAP_HEIGHT);
        Rect headerBounds = new Rect(0, headerY, hatW, row.finalRowH);
        return new ThreadLayout(thread, capBounds, headerBounds, row.labels, row.slots, row.exprLayouts, Collections.<BlockLayout>emptyList());
    }

    public List<BlockLayout> layoutDragBlock(EditorBlock block, IRenderContext rc) {
        List<BlockLayout> out = new ArrayList<BlockLayout>();
        layoutBlock(null, null, null, 0, block, 0, 0, MIN_BLOCK_WIDTH, rc, out, null, null, null);
        return out;
    }

    public List<BlockLayout> layoutDragBlockChain(List<EditorBlock> chain, IRenderContext rc) {
        List<BlockLayout> out = new ArrayList<BlockLayout>();
        if (chain != null && !chain.isEmpty()) {
            layoutBlockList(null, null, null, chain, 0, 0, MIN_BLOCK_WIDTH, rc, out, null, null, null);
        }
        return out;
    }

    public ThreadLayout layoutPrototypeThread(EditorThread thread, int x, int y, IRenderContext rc) {
        int headerY = y + HAT_CAP_HEIGHT;
        RowBuilder row = new RowBuilder(rc, thread, null, x, HAT_HEADER_HEIGHT, MIN_HAT_WIDTH, false);
        populateThreadRow(row, thread);
        row.layoutAt(headerY, null, null);
        int hatW = Math.max(MIN_HAT_WIDTH, row.finalWidth);
        Rect capBounds = new Rect(x, y, Math.min(86, Math.max(48, hatW - 18)), HAT_CAP_HEIGHT);
        Rect headerBounds = new Rect(x, headerY, hatW, row.finalRowH);
        return new ThreadLayout(thread, capBounds, headerBounds, row.labels, row.slots, row.exprLayouts, Collections.<BlockLayout>emptyList());
    }

    public List<BlockLayout> layoutPrototypeBlock(EditorBlock block, int x, int y, IRenderContext rc) {
        List<BlockLayout> out = new ArrayList<BlockLayout>();
        layoutBlock(null, null, null, 0, block, x, y, MIN_PROTOTYPE_WIDTH, rc, out, null, null, null);
        return out;
    }

    public ExprLayout layoutPrototypeExpr(EditorExpr expr, int x, int y, IRenderContext rc) {
        int h = computeExprHeight(expr);
        ParamSlot.SlotShape shape = (expr != null && expr.isBooleanExpr())
                ? ParamSlot.SlotShape.DIAMOND
                : ParamSlot.SlotShape.CAPSULE;
        return layoutExprNode(expr, shape, x, y, h, rc, null, null, null, null);
    }

    private ThreadLayout layoutThread(
            EditorThread thread,
            IRenderContext rc,
            List<ParamSlot> allSlots,
            List<SnapTarget> stmtSnaps,
            List<SnapTarget> exprSnaps
    ) {
        int x = (int) Math.round(thread.getX());
        int y = (int) Math.round(thread.getY());
        int headerY = y + HAT_CAP_HEIGHT;

        RowBuilder row = new RowBuilder(rc, thread, null, x, HAT_HEADER_HEIGHT, MIN_HAT_WIDTH, true);
        populateThreadRow(row, thread);
        row.layoutAt(headerY, allSlots, exprSnaps);

        int hatW = Math.max(MIN_HAT_WIDTH, row.finalWidth);
        Rect capBounds = new Rect(x, y, Math.min(116, Math.max(48, hatW - 24)), HAT_CAP_HEIGHT);
        Rect headerBounds = new Rect(x, headerY, hatW, row.finalRowH);

        registerSlots(row.slots, allSlots, exprSnaps);

        List<BlockLayout> blockLayouts = new ArrayList<BlockLayout>();
        int bodyStartY = headerBounds.bottom() + BLOCK_GAP;
        layoutBlockList(
                thread,
                null,
                null,
                thread.getBody(),
                x,
                bodyStartY,
                MIN_BLOCK_WIDTH,
                rc,
                blockLayouts,
                allSlots,
                stmtSnaps,
                exprSnaps
        );

        return new ThreadLayout(thread, capBounds, headerBounds, row.labels, row.slots, row.exprLayouts, blockLayouts);
    }

    private FloatingStackLayout layoutFloatingStack(
            FloatingStack stack,
            IRenderContext rc,
            List<ParamSlot> allSlots,
            List<SnapTarget> stmtSnaps,
            List<SnapTarget> exprSnaps
    ) {
        int x = (int) Math.round(stack.getX());
        int y = (int) Math.round(stack.getY());
        List<BlockLayout> blocks = new ArrayList<BlockLayout>();
        layoutBlockList(
                null,
                stack,
                null,
                stack.getBlocks(),
                x,
                y,
                MIN_BLOCK_WIDTH,
                rc,
                blocks,
                allSlots,
                stmtSnaps,
                exprSnaps
        );

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (BlockLayout bl : blocks) {
            minX = Math.min(minX, bl.totalBounds.x);
            minY = Math.min(minY, bl.totalBounds.y);
            maxX = Math.max(maxX, bl.totalBounds.right());
            maxY = Math.max(maxY, bl.totalBounds.bottom());
        }
        Rect total = (minX <= maxX && minY <= maxY)
                ? new Rect(minX, minY, maxX - minX, maxY - minY)
                : new Rect(x, y, MIN_BLOCK_WIDTH, BLOCK_ROW_HEIGHT);
        return new FloatingStackLayout(stack, total, blocks);
    }

    private void populateThreadRow(RowBuilder row, final EditorThread thread) {
        row.addLabel("on", 0xFFFDE68A);
        row.addCycleChip(
                new ParamSlot.StringGetter() {
                    @Override
                    public String get() {
                        return thread.getTriggerType().name();
                    }
                },
                new ParamSlot.ActionCallback() {
                    @Override
                    public void run() {
                        TriggerType[] vals = TriggerType.values();
                        thread.setTriggerType(vals[(thread.getTriggerType().ordinal() + 1) % vals.length]);
                    }
                }
        );

        if (thread.getTriggerType() == TriggerType.HOTKEY) {
            row.addTextChip(
                    ParamSlot.ParamKind.TEXT,
                    new ParamSlot.StringGetter() {
                        @Override
                        public String get() {
                            return thread.getHotkey();
                        }
                    },
                    new ParamSlot.StringSetter() {
                        @Override
                        public void set(String value) {
                            thread.setHotkey(value);
                        }
                    }
            );
        } else if (thread.getTriggerType() == TriggerType.ON_MESSAGE) {
            row.addTextChip(
                    ParamSlot.ParamKind.TEXT,
                    new ParamSlot.StringGetter() {
                        @Override
                        public String get() {
                            return thread.getMessageName();
                        }
                    },
                    new ParamSlot.StringSetter() {
                        @Override
                        public void set(String value) {
                            thread.setMessageName(value);
                        }
                    }
            );
        } else if (thread.getTriggerType() == TriggerType.ON_CONDITION) {
            row.addExprChip(
                    ParamSlot.SlotShape.DIAMOND,
                    new ParamSlot.ExprGetter() {
                        @Override
                        public EditorExpr get() {
                            return thread.getCondition();
                        }
                    },
                    new ParamSlot.ExprSetter() {
                        @Override
                        public void set(EditorExpr expr) {
                            thread.setCondition(expr);
                        }
                    }
            );
        }

        row.addCycleChip(
                new ParamSlot.StringGetter() {
                    @Override
                    public String get() {
                        return thread.getReentryPolicy().name();
                    }
                },
                new ParamSlot.ActionCallback() {
                    @Override
                    public void run() {
                        ReentryPolicy[] vals = ReentryPolicy.values();
                        thread.setReentryPolicy(vals[(thread.getReentryPolicy().ordinal() + 1) % vals.length]);
                    }
                }
        );

        row.addLabel("P", 0xFFFDE68A);
        row.addTextChip(
                ParamSlot.ParamKind.NUMBER,
                new ParamSlot.StringGetter() {
                    @Override
                    public String get() {
                        return Integer.toString(thread.getPriority());
                    }
                },
                new ParamSlot.StringSetter() {
                    @Override
                    public void set(String value) {
                        try {
                            thread.setPriority((int) Math.round(Double.parseDouble(value.trim())));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
        );
    }

    private int layoutBlockList(
            EditorThread ownerThread,
            FloatingStack ownerFloatingStack,
            EditorBlock ownerCBlock,
            List<EditorBlock> list,
            int x,
            int startY,
            int minWidth,
            IRenderContext rc,
            List<BlockLayout> outBlocks,
            List<ParamSlot> allSlots,
            List<SnapTarget> stmtSnaps,
            List<SnapTarget> exprSnaps
    ) {
        int curY = startY;
        if (stmtSnaps != null) {
            boolean showGap0 = activeInsertPreview != null
                    && activeInsertPreview.targetList == list
                    && activeInsertPreview.insertIndex == 0;
            if (showGap0) {
                int gapH = Math.max(BLOCK_ROW_HEIGHT, activeInsertPreview.gapHeight);
                stmtSnaps.add(createStatementSnap(
                        ownerThread,
                        ownerFloatingStack,
                        ownerCBlock,
                        list,
                        0,
                        new Rect(x, curY, Math.max(minWidth, 108), gapH)
                ));
                curY += gapH;
            } else {
                stmtSnaps.add(createStatementSnap(
                        ownerThread,
                        ownerFloatingStack,
                        ownerCBlock,
                        list,
                        0,
                        new Rect(x, curY - 3, Math.max(minWidth, 108), 6)
                ));
            }
        }

        for (int i = 0; i < list.size(); i++) {
            EditorBlock block = list.get(i);
            BlockLayout laidOut = layoutBlock(
                    ownerThread,
                    ownerFloatingStack,
                    list,
                    i,
                    block,
                    x,
                    curY,
                    minWidth,
                    rc,
                    outBlocks,
                    allSlots,
                    stmtSnaps,
                    exprSnaps
            );
            curY = laidOut.totalBounds.bottom() + BLOCK_GAP;
            if (stmtSnaps != null && !block.isTerminator()) {
                int nextIdx = i + 1;
                boolean showGap = activeInsertPreview != null
                        && activeInsertPreview.targetList == list
                        && activeInsertPreview.insertIndex == nextIdx;
                if (showGap) {
                    int gapH = Math.max(BLOCK_ROW_HEIGHT, activeInsertPreview.gapHeight);
                    stmtSnaps.add(createStatementSnap(
                            ownerThread,
                            ownerFloatingStack,
                            ownerCBlock,
                            list,
                            nextIdx,
                            new Rect(x, curY, Math.max(minWidth, laidOut.headerBounds.w), gapH)
                    ));
                    curY += gapH;
                } else {
                    stmtSnaps.add(createStatementSnap(
                            ownerThread,
                            ownerFloatingStack,
                            ownerCBlock,
                            list,
                            nextIdx,
                            new Rect(x, curY - 3, laidOut.headerBounds.w, 6)
                    ));
                }
            }
        }
        return curY - startY;
    }

    private static SnapTarget createStatementSnap(
            EditorThread ownerThread,
            FloatingStack ownerFloatingStack,
            EditorBlock ownerCBlock,
            List<EditorBlock> list,
            int index,
            Rect indicator
    ) {
        if (ownerFloatingStack != null && ownerThread == null) {
            return SnapTarget.floatingInsert(ownerFloatingStack, ownerCBlock, list, index, indicator);
        }
        return SnapTarget.statementInsert(ownerThread, ownerCBlock, list, index, indicator);
    }

    private BlockLayout layoutBlock(
            EditorThread ownerThread,
            FloatingStack ownerFloatingStack,
            List<EditorBlock> parentList,
            int indexInParent,
            EditorBlock block,
            int x,
            int y,
            int minWidth,
            IRenderContext rc,
            List<BlockLayout> outBlocks,
            List<ParamSlot> allSlots,
            List<SnapTarget> stmtSnaps,
            List<SnapTarget> exprSnaps
    ) {
        boolean interactive = allSlots != null;
        int effectiveMinW = block.isCBlock() ? Math.max(minWidth, MIN_C_BLOCK_WIDTH) : minWidth;
        RowBuilder row = new RowBuilder(rc, ownerThread, block, x, BLOCK_ROW_HEIGHT, effectiveMinW, interactive);
        populateBlockRow(row, block);
        row.layoutAt(y, allSlots, exprSnaps);

        int headerW = row.finalWidth;
        Rect headerBounds = new Rect(x, y, headerW, row.finalRowH);
        if (interactive) {
            registerSlots(row.slots, allSlots, exprSnaps);
        }

        if (!block.isCBlock()) {
            BlockLayout layout = new BlockLayout(
                    ownerThread,
                    ownerFloatingStack,
                    parentList,
                    indexInParent,
                    block,
                    headerBounds,
                    headerBounds,
                    null,
                    null,
                    row.labels,
                    row.slots,
                    row.exprLayouts
            );
            outBlocks.add(layout);
            return layout;
        }

        int innerX = x + C_SPINE_WIDTH;
        int doStartY = headerBounds.bottom() + BLOCK_GAP;
        List<BlockLayout> childDoLayouts = new ArrayList<BlockLayout>();
        int doHeight = layoutBlockList(
                ownerThread,
                ownerFloatingStack,
                block,
                block.getDoBlocks(),
                innerX,
                doStartY,
                MIN_BLOCK_WIDTH,
                rc,
                childDoLayouts,
                allSlots,
                stmtSnaps,
                exprSnaps
        );
        int effectiveDoH = Math.max(EMPTY_C_BODY_HEIGHT, doHeight);
        int curBottom = doStartY + effectiveDoH;

        Rect elseBarBounds = null;
        int maxChildRight = x + headerW;
        for (BlockLayout cl : childDoLayouts) {
            maxChildRight = Math.max(maxChildRight, cl.totalBounds.right());
        }
        int footerW = Math.max(headerW, maxChildRight - x);
        Rect footerBounds = new Rect(x, curBottom, footerW, C_FOOTER_HEIGHT);
        Rect totalBounds = new Rect(x, y, footerW, footerBounds.bottom() - y);

        BlockLayout layout = new BlockLayout(
                ownerThread,
                ownerFloatingStack,
                parentList,
                indexInParent,
                block,
                headerBounds,
                totalBounds,
                elseBarBounds,
                footerBounds,
                row.labels,
                row.slots,
                row.exprLayouts
        );
        outBlocks.add(layout);
        outBlocks.addAll(childDoLayouts);
        return layout;
    }

    public static int computeExprHeight(EditorExpr expr) {
        if (expr == null) {
            return EXPR_BASE_HEIGHT;
        }
        int maxChild = 0;
        EditorExpr[] children = {
                expr.getLeft(), expr.getRight(),
                expr.getXExpr(), expr.getYExpr(), expr.getZExpr(),
                expr.getIndexExpr(), expr.getItemIdExpr(), expr.getMaxDistanceExpr()
        };
        for (EditorExpr child : children) {
            if (child != null) {
                maxChild = Math.max(maxChild, computeExprHeight(child));
            } else if (expectsChildSlot(expr.getOp())) {
                maxChild = Math.max(maxChild, EXPR_BASE_HEIGHT);
            }
        }
        if (maxChild == 0) {
            return EXPR_BASE_HEIGHT;
        }
        return maxChild + EXPR_PAD_Y * 2;
    }

    private static boolean expectsChildSlot(ExprOp op) {
        switch (op) {
            case CONST_NUMBER:
            case CONST_BOOL:
            case CONST_STRING:
            case GET_VAR:
            case GET_PLAYER_POS:
            case GET_PLAYER_YAW:
            case GET_PLAYER_PITCH:
            case GET_PLAYER_HEALTH:
            case GET_PLAYER_HUNGER:
            case IS_GUI_OPEN:
            case IS_WINDOW_FOCUSED:
                return false;
            default:
                return true;
        }
    }

    private ExprLayout layoutExprNode(
            final EditorExpr expr,
            ParamSlot.SlotShape expectedShape,
            int x,
            int y,
            int h,
            IRenderContext rc,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            List<ParamSlot> allSlots,
            List<SnapTarget> exprSnaps
    ) {
        List<TextSegment> labels = new ArrayList<TextSegment>();
        List<ExprLayout> children = new ArrayList<ExprLayout>();
        List<ParamSlot> ownSlots = new ArrayList<ParamSlot>();
        int textY = BlockShapeRenderer.centerTextY(y, h, rc);

        if (expr == null) {
            boolean editingEmpty = editingNextEmptyExpr && activeLiveEdit != null;
            editingNextEmptyExpr = false;
            if (expectedShape == ParamSlot.SlotShape.DIAMOND) {
                int w = Math.max(22, h + 4);
                return new ExprLayout(null, new Rect(x, y, w, h), ParamSlot.SlotShape.DIAMOND,
                        EMPTY_SLOT_FILL, EMPTY_SLOT_BORDER, labels, children, ownSlots);
            }
            if (editingEmpty) {
                String txt = activeLiveEdit.liveText;
                int w = Math.max(26, rc.measureTextWidth(txt) + 14);
                int eFill = activeLiveEdit.invalidInput ? 0xFFDC2626 : EMPTY_SLOT_FILL;
                int eBorder = activeLiveEdit.invalidInput ? 0xFFFCA5A5 : 0xFF38BDF8;
                ExprLayout el = new ExprLayout(null, new Rect(x, y, w, h), expectedShape, eFill, eBorder, labels, children, ownSlots);
                el.editingLive = true;
                el.editText = txt;
                el.editCursor = activeLiveEdit.cursor;
                el.editSelectAll = activeLiveEdit.selectAllPending;
                el.editInvalid = activeLiveEdit.invalidInput;
                el.editTextX = x + (w - rc.measureTextWidth(txt)) / 2;
                el.editTextY = textY;
                activeLiveEditBounds = el.bounds;
                return el;
            }
            int w = 26;
            return new ExprLayout(null, new Rect(x, y, w, h), expectedShape, EMPTY_SLOT_FILL, EMPTY_SLOT_BORDER, labels, children, ownSlots);
        }

        ParamSlot.SlotShape actualShape = expr.isBooleanExpr()
                ? ParamSlot.SlotShape.DIAMOND
                : ParamSlot.SlotShape.CAPSULE;
        int fill = expr.getCategoryColor();
        int border = brightenOrDarkenBorder(fill);
        int chamfer = Math.max(2, Math.min((h - 2) / 2, (h + 1) / 3));
        int pad = actualShape == ParamSlot.SlotShape.DIAMOND ? (chamfer + 4) : Math.max(7, (h / 2) / 2 + 3);
        int cursorX = x + pad;
        final int textColor = 0xFFF8FAFC;
        boolean editingSelf = (allSlots != null && activeLiveEdit != null && activeLiveEdit.targetExpr == expr);

        switch (expr.getOp()) {
            case CONST_NUMBER: {
                if (editingSelf) {
                    String txt = activeLiveEdit.liveText;
                    int w = Math.max(24, rc.measureTextWidth(txt) + pad * 2);
                    int eFill = activeLiveEdit.invalidInput ? 0xFFDC2626 : EMPTY_SLOT_FILL;
                    int eBorder = activeLiveEdit.invalidInput ? 0xFFFCA5A5 : 0xFF38BDF8;
                    ExprLayout el = new ExprLayout(expr, new Rect(x, y, w, h), ParamSlot.SlotShape.CAPSULE, eFill, eBorder, labels, children, ownSlots);
                    el.editingLive = true;
                    el.editText = txt;
                    el.editCursor = activeLiveEdit.cursor;
                    el.editSelectAll = activeLiveEdit.selectAllPending;
                    el.editInvalid = activeLiveEdit.invalidInput;
                    el.editTextX = x + (w - rc.measureTextWidth(txt)) / 2;
                    el.editTextY = textY;
                    activeLiveEditBounds = el.bounds;
                    return el;
                }
                String txt = trimNum(expr.getNumberValue());
                int w = Math.max(24, rc.measureTextWidth(txt) + pad * 2);
                labels.add(new TextSegment(x + (w - rc.measureTextWidth(txt)) / 2, textY, txt, 0xFFE2E8F0));
                return new ExprLayout(expr, new Rect(x, y, w, h), ParamSlot.SlotShape.CAPSULE, fill, EMPTY_SLOT_BORDER, labels, children, ownSlots);
            }
            case CONST_BOOL: {
                String txt = expr.isBooleanValue() ? "true" : "false";
                int w = Math.max(Math.max(38, h + 16), rc.measureTextWidth(txt) + pad * 2);
                labels.add(new TextSegment(x + (w - rc.measureTextWidth(txt)) / 2, textY, txt, expr.isBooleanValue() ? 0xFF86EFAC : 0xFFFCA5A5));
                return new ExprLayout(expr, new Rect(x, y, w, h), ParamSlot.SlotShape.DIAMOND, fill, EMPTY_SLOT_BORDER, labels, children, ownSlots);
            }
            case CONST_STRING: {
                if (editingSelf) {
                    String txt = activeLiveEdit.liveText;
                    int w = Math.max(26, rc.measureTextWidth(txt) + pad * 2);
                    int eFill = activeLiveEdit.invalidInput ? 0xFFDC2626 : EMPTY_SLOT_FILL;
                    int eBorder = activeLiveEdit.invalidInput ? 0xFFFCA5A5 : 0xFF38BDF8;
                    ExprLayout el = new ExprLayout(expr, new Rect(x, y, w, h), ParamSlot.SlotShape.CAPSULE, eFill, eBorder, labels, children, ownSlots);
                    el.editingLive = true;
                    el.editText = txt;
                    el.editCursor = activeLiveEdit.cursor;
                    el.editSelectAll = activeLiveEdit.selectAllPending;
                    el.editInvalid = activeLiveEdit.invalidInput;
                    el.editTextX = x + (w - rc.measureTextWidth(txt)) / 2;
                    el.editTextY = textY;
                    activeLiveEditBounds = el.bounds;
                    return el;
                }
                String txt = expr.getStringValue() == null ? "" : expr.getStringValue();
                int w = Math.max(26, rc.measureTextWidth(txt) + pad * 2);
                labels.add(new TextSegment(x + (w - rc.measureTextWidth(txt)) / 2, textY, txt, 0xFFFDE68A));
                return new ExprLayout(expr, new Rect(x, y, w, h), ParamSlot.SlotShape.CAPSULE, fill, EMPTY_SLOT_BORDER, labels, children, ownSlots);
            }
            case GET_VAR: {
                if (editingSelf) {
                    String txt = activeLiveEdit.liveText;
                    int w = Math.max(28, rc.measureTextWidth(txt) + pad * 2);
                    int eFill = activeLiveEdit.invalidInput ? 0xFFDC2626 : fill;
                    int eBorder = activeLiveEdit.invalidInput ? 0xFFFCA5A5 : 0xFF38BDF8;
                    ExprLayout el = new ExprLayout(expr, new Rect(x, y, w, h), ParamSlot.SlotShape.CAPSULE, eFill, eBorder, labels, children, ownSlots);
                    el.editingLive = true;
                    el.editText = txt;
                    el.editCursor = activeLiveEdit.cursor;
                    el.editSelectAll = activeLiveEdit.selectAllPending;
                    el.editInvalid = activeLiveEdit.invalidInput;
                    el.editTextX = x + (w - rc.measureTextWidth(txt)) / 2;
                    el.editTextY = textY;
                    activeLiveEditBounds = el.bounds;
                    return el;
                }
                String txt = (expr.getName() == null || expr.getName().isEmpty()) ? "var" : expr.getName();
                int w = Math.max(28, rc.measureTextWidth(txt) + pad * 2);
                labels.add(new TextSegment(x + (w - rc.measureTextWidth(txt)) / 2, textY, txt, textColor));
                return new ExprLayout(expr, new Rect(x, y, w, h), ParamSlot.SlotShape.CAPSULE, fill, border, labels, children, ownSlots);
            }
            case LIST_LENGTH: {
                String prefix = "len";
                labels.add(new TextSegment(cursorX, textY, prefix, textColor));
                cursorX += rc.measureTextWidth(prefix) + 4;
                cursorX = addInlineExprTextSlot(expr, true, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots, exprSnaps);
                cursorX -= 4;
                break;
            }
            case LIST_GET: {
                String p1 = "item";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getIndexExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return expr.getIndexExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr child) {
                                expr.setIndexExpr(child);
                            }
                        }
                );
                String p2 = "of";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2) + 4;
                cursorX = addInlineExprTextSlot(expr, true, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots, exprSnaps);
                cursorX -= 4;
                break;
            }
            case IS_KEY_DOWN: {
                String p1 = "key";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                String keyText = expr.getLogicalKey() == null ? LogicalKey.FORWARD.name() : expr.getLogicalKey().name();
                int kw = Math.max(30, rc.measureTextWidth(keyText) + 10);
                int kh = EXPR_BASE_HEIGHT;
                int ky = y + (h - kh) / 2;
                ParamSlot keySlot = new ParamSlot(
                        new Rect(cursorX, ky, kw, kh),
                        ParamSlot.ParamKind.ENUM_CYCLE,
                        ParamSlot.SlotShape.RECT,
                        ownerThread,
                        ownerBlock,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return expr.getLogicalKey() == null ? LogicalKey.FORWARD.name() : expr.getLogicalKey().name();
                            }
                        },
                        null,
                        null,
                        null,
                        new ParamSlot.ActionCallback() {
                            @Override
                            public void run() {
                                LogicalKey[] keys = LogicalKey.values();
                                LogicalKey cur = expr.getLogicalKey() == null ? LogicalKey.FORWARD : expr.getLogicalKey();
                                expr.setLogicalKey(keys[(cur.ordinal() + 1) % keys.length]);
                            }
                        }
                );
                ownSlots.add(keySlot);
                if (allSlots != null) {
                    allSlots.add(keySlot);
                }
                cursorX += kw + 4;
                String p2 = "down";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2);
                break;
            }
            case CONST_VEC3: {
                String p1 = "vec";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getXExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getXExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setXExpr(c); } });
                cursorX = addNestedExprSlot(expr.getYExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getYExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setYExpr(c); } });
                cursorX = addNestedExprSlot(expr.getZExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getZExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setZExpr(c); } });
                cursorX -= 4;
                break;
            }
            case FIND_HOTBAR_SLOT:
            case FIND_INVENTORY_SLOT: {
                String lbl = expr.getOp() == ExprOp.FIND_HOTBAR_SLOT ? "hotbar" : "inv";
                labels.add(new TextSegment(cursorX, textY, lbl, textColor));
                cursorX += rc.measureTextWidth(lbl) + 4;
                cursorX = addNestedExprSlot(expr.getItemIdExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getItemIdExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setItemIdExpr(c); } });
                cursorX -= 4;
                break;
            }
            case GET_TARGETED_BLOCK: {
                String lbl = "target";
                labels.add(new TextSegment(cursorX, textY, lbl, textColor));
                cursorX += rc.measureTextWidth(lbl) + 4;
                cursorX = addNestedExprSlot(expr.getMaxDistanceExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getMaxDistanceExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setMaxDistanceExpr(c); } });
                cursorX -= 4;
                break;
            }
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
            case NOT: {
                String fn = unaryLabel(expr.getOp());
                labels.add(new TextSegment(cursorX, textY, fn, textColor));
                cursorX += rc.measureTextWidth(fn) + 4;
                ParamSlot.SlotShape childShape = expr.getOp() == ExprOp.NOT
                        ? ParamSlot.SlotShape.DIAMOND
                        : ParamSlot.SlotShape.CAPSULE;
                cursorX = addNestedExprSlot(expr.getLeft(), childShape, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                cursorX -= 4;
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
            case XOR: {
                boolean boolLogic = expr.getOp() == ExprOp.AND || expr.getOp() == ExprOp.OR || expr.getOp() == ExprOp.XOR;
                boolean isComparison = expr.getOp() == ExprOp.EQ || expr.getOp() == ExprOp.NEQ
                        || expr.getOp() == ExprOp.LT || expr.getOp() == ExprOp.LTE
                        || expr.getOp() == ExprOp.GT || expr.getOp() == ExprOp.GTE;
                ParamSlot.SlotShape childShape = boolLogic
                        ? ParamSlot.SlotShape.DIAMOND
                        : ParamSlot.SlotShape.CAPSULE;
                cursorX = addNestedExprSlot(expr.getLeft(), childShape, isComparison, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                String opSym = binaryLabel(expr.getOp());
                labels.add(new TextSegment(cursorX, textY, opSym, textColor));
                cursorX += rc.measureTextWidth(opSym) + 4;
                cursorX = addNestedExprSlot(expr.getRight(), childShape, isComparison, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getRight(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setRight(c); } });
                cursorX -= 4;
                break;
            }
            default: {
                String lbl = leafInfoLabel(expr.getOp());
                labels.add(new TextSegment(cursorX, textY, lbl, textColor));
                cursorX += rc.measureTextWidth(lbl);
                break;
            }
        }

        int minW = actualShape == ParamSlot.SlotShape.DIAMOND ? Math.max(30, h + 14) : 28;
        int totalW = Math.max(minW, (cursorX - x) + pad);
        return new ExprLayout(expr, new Rect(x, y, totalW, h), actualShape, fill, border, labels, children, ownSlots);
    }

    private int addInlineExprTextSlot(
            final EditorExpr ownerExpr,
            boolean listName,
            int cursorX,
            int parentY,
            int parentH,
            IRenderContext rc,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            List<ParamSlot> ownSlots,
            List<ParamSlot> allSlots,
            List<SnapTarget> exprSnaps
    ) {
        int slotIdx = ownSlots.size();
        boolean editingThis = allSlots != null
                && activeLiveEdit != null
                && activeLiveEdit.matchesSlot(ownerThread, ownerBlock, ownerExpr, slotIdx);
        String rawName = ownerExpr.getName() == null ? "" : ownerExpr.getName();
        String txt = editingThis ? activeLiveEdit.liveText : rawName;
        int w = Math.max(28, rc.measureTextWidth(txt) + 14);
        int ch = EXPR_BASE_HEIGHT;
        int cy = parentY + (parentH - ch) / 2;
        Rect rect = new Rect(cursorX, cy, w, ch);
        if (editingThis) {
            activeLiveEditBounds = rect;
        }
        ParamSlot slot = new ParamSlot(
                rect,
                ParamSlot.ParamKind.VAR_SLOT,
                ParamSlot.SlotShape.CAPSULE,
                false,
                listName,
                ownerThread,
                ownerBlock,
                ownerExpr,
                slotIdx,
                editingThis,
                new ParamSlot.StringGetter() {
                    @Override
                    public String get() {
                        return ownerExpr.getName();
                    }
                },
                new ParamSlot.StringSetter() {
                    @Override
                    public void set(String value) {
                        ownerExpr.setName(value);
                    }
                },
                null,
                null,
                null
        );
        ownSlots.add(slot);
        if (allSlots != null) {
            allSlots.add(slot);
        }
        if (exprSnaps != null) {
            exprSnaps.add(SnapTarget.exprReplace(slot));
        }
        return cursorX + w + 4;
    }

    private int addNestedExprSlot(
            EditorExpr child,
            ParamSlot.SlotShape shape,
            boolean acceptsAnyExpr,
            int cursorX,
            int parentY,
            int parentH,
            IRenderContext rc,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            EditorExpr ownerParentExpr,
            List<ExprLayout> children,
            List<ParamSlot> ownSlots,
            List<ParamSlot> allSlots,
            List<SnapTarget> exprSnaps,
            ParamSlot.ExprGetter getter,
            ParamSlot.ExprSetter setter
    ) {
        int slotIdx = ownSlots.size();
        boolean editingEmpty = allSlots != null
                && child == null
                && activeLiveEdit != null
                && activeLiveEdit.matchesSlot(ownerThread, ownerBlock, ownerParentExpr, slotIdx);
        editingNextEmptyExpr = editingEmpty;
        int ch = computeExprHeight(child);
        int cy = parentY + (parentH - ch) / 2;
        ExprLayout childLayout = layoutExprNode(
                child,
                shape,
                cursorX,
                cy,
                ch,
                rc,
                ownerThread,
                ownerBlock,
                allSlots,
                exprSnaps
        );
        editingNextEmptyExpr = false;
        children.add(childLayout);
        ParamSlot slot = new ParamSlot(
                childLayout.bounds,
                ParamSlot.ParamKind.EXPR_SLOT,
                shape,
                acceptsAnyExpr,
                false,
                ownerThread,
                ownerBlock,
                ownerParentExpr,
                slotIdx,
                editingEmpty,
                null,
                null,
                getter,
                setter,
                null
        );
        ownSlots.add(slot);
        if (allSlots != null) {
            allSlots.add(slot);
        }
        if (exprSnaps != null) {
            exprSnaps.add(SnapTarget.exprReplace(slot));
        }
        return cursorX + childLayout.bounds.w + 4;
    }

    private static int brightenOrDarkenBorder(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.max(0, Math.round(((argb >>> 16) & 0xFF) * 0.65f));
        int g = Math.max(0, Math.round(((argb >>> 8) & 0xFF) * 0.65f));
        int b = Math.max(0, Math.round((argb & 0xFF) * 0.65f));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static String trimNum(double val) {
        if (val == Math.rint(val) && Math.abs(val) < 1e9) {
            return Long.toString((long) val);
        }
        return Double.toString(val);
    }

    private static String unaryLabel(ExprOp op) {
        switch (op) {
            case NEG: return "-";
            case ABS: return "abs";
            case FLOOR: return "floor";
            case CEIL: return "ceil";
            case ROUND: return "round";
            case SQRT: return "sqrt";
            case STR_LENGTH: return "strlen";
            case VEC3_X: return "vec.x";
            case VEC3_Y: return "vec.y";
            case VEC3_Z: return "vec.z";
            case VEC3_LENGTH: return "vec.len";
            case NOT: return "not";
            default: return op.name().toLowerCase();
        }
    }

    private static String binaryLabel(ExprOp op) {
        switch (op) {
            case ADD: return "+";
            case SUB: return "-";
            case MUL: return "*";
            case DIV: return "/";
            case MOD: return "%";
            case POW: return "^";
            case MIN: return "min";
            case MAX: return "max";
            case CONCAT: return "join";
            case VEC3_ADD: return "v+";
            case VEC3_SUB: return "v-";
            case VEC3_SCALE: return "v*";
            case VEC3_DISTANCE: return "dist";
            case EQ: return "=";
            case NEQ: return "!=";
            case LT: return "<";
            case LTE: return "<=";
            case GT: return ">";
            case GTE: return ">=";
            case AND: return "and";
            case OR: return "or";
            case XOR: return "xor";
            default: return op.name();
        }
    }

    private static String leafInfoLabel(ExprOp op) {
        switch (op) {
            case GET_PLAYER_HUNGER: return "hunger";
            case GET_PLAYER_HEALTH: return "health";
            case GET_PLAYER_POS: return "player pos";
            case GET_PLAYER_YAW: return "yaw";
            case GET_PLAYER_PITCH: return "pitch";
            case IS_GUI_OPEN: return "gui open";
            case IS_WINDOW_FOCUSED: return "focused";
            default: return op.name().toLowerCase();
        }
    }

    private void populateBlockRow(RowBuilder row, final EditorBlock block) {
        final int textColor = 0xFFF8FAFC;
        switch (block.getOp()) {
            case IF:
                row.addLabel("if", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.DIAMOND,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getCondition();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setCondition(expr);
                            }
                        }
                );
                break;
            case ELSE_IF:
                row.addLabel("else if", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.DIAMOND,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getCondition();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setCondition(expr);
                            }
                        }
                );
                break;
            case ELSE:
                row.addLabel("else", textColor);
                break;
            case WHILE:
                row.addLabel("while", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.DIAMOND,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getCondition();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setCondition(expr);
                            }
                        }
                );
                row.addBoolChip(
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.isAutoYield() ? "yield:ON" : "yield:OFF";
                            }
                        },
                        new ParamSlot.ActionCallback() {
                            @Override
                            public void run() {
                                block.setAutoYield(!block.isAutoYield());
                            }
                        }
                );
                break;
            case REPEAT:
                row.addLabel("repeat", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getCountExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setCountExpr(expr);
                            }
                        }
                );
                row.addBoolChip(
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.isAutoYield() ? "yield:ON" : "yield:OFF";
                            }
                        },
                        new ParamSlot.ActionCallback() {
                            @Override
                            public void run() {
                                block.setAutoYield(!block.isAutoYield());
                            }
                        }
                );
                break;
            case FOR:
                row.addLabel("for", textColor);
                row.addLocalVarSourceChip(
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                String v = block.getVarName();
                                return (v == null || v.trim().isEmpty()) ? "i" : v;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                String clean = value == null ? "" : value.trim().replace(' ', '_');
                                block.setVarName(clean.isEmpty() ? "i" : clean);
                            }
                        }
                );
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getFromExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setFromExpr(expr);
                            }
                        }
                );
                row.addLabel("to", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getToExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setToExpr(expr);
                            }
                        }
                );
                row.addLabel("by", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getStepExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setStepExpr(expr);
                            }
                        }
                );
                row.addBoolChip(
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.isAutoYield() ? "yield:ON" : "yield:OFF";
                            }
                        },
                        new ParamSlot.ActionCallback() {
                            @Override
                            public void run() {
                                block.setAutoYield(!block.isAutoYield());
                            }
                        }
                );
                break;
            case WAIT_TICKS:
                row.addLabel("wait", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getTicksExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setTicksExpr(expr);
                            }
                        }
                );
                row.addLabel("ticks", textColor);
                break;
            case WAIT_UNTIL:
                row.addLabel("wait until", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.DIAMOND,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getCondition();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setCondition(expr);
                            }
                        }
                );
                break;
            case KEY_HOLD:
                row.addLabel("hold key", textColor);
                row.addCycleChip(
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                LogicalKey k = block.getLogicalKey();
                                return k == null ? LogicalKey.FORWARD.name() : k.name();
                            }
                        },
                        new ParamSlot.ActionCallback() {
                            @Override
                            public void run() {
                                LogicalKey[] keys = LogicalKey.values();
                                LogicalKey cur = block.getLogicalKey() == null ? LogicalKey.FORWARD : block.getLogicalKey();
                                block.setLogicalKey(keys[(cur.ordinal() + 1) % keys.length]);
                            }
                        }
                );
                row.addLabel("ticks", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getTicksExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setTicksExpr(expr);
                            }
                        }
                );
                break;
            case KEY_PRESS:
                row.addLabel("press key", textColor);
                row.addCycleChip(
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                LogicalKey k = block.getLogicalKey();
                                return k == null ? LogicalKey.JUMP.name() : k.name();
                            }
                        },
                        new ParamSlot.ActionCallback() {
                            @Override
                            public void run() {
                                LogicalKey[] keys = LogicalKey.values();
                                LogicalKey cur = block.getLogicalKey() == null ? LogicalKey.JUMP : block.getLogicalKey();
                                block.setLogicalKey(keys[(cur.ordinal() + 1) % keys.length]);
                            }
                        }
                );
                break;
            case SELECT_ITEM:
                row.addLabel("select item", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getItemIdExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setItemIdExpr(expr);
                            }
                        }
                );
                break;
            case SELECT_SLOT:
                row.addLabel("select slot", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getSlotExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setSlotExpr(expr);
                            }
                        }
                );
                break;
            case SMOOTH_LOOK:
                row.addLabel("look yaw", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getYawExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setYawExpr(expr);
                            }
                        }
                );
                row.addLabel("pitch", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getPitchExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setPitchExpr(expr);
                            }
                        }
                );
                row.addLabel("t", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getDurationTicksExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setDurationTicksExpr(expr);
                            }
                        }
                );
                break;
            case SET_VAR:
            case CHANGE_VAR:
                row.addLabel(block.getOp() == BlockOp.SET_VAR ? "set" : "change", textColor);
                row.addVarChip(
                        false,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.getVarName();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                block.setVarName(value);
                            }
                        }
                );
                row.addLabel(block.getOp() == BlockOp.SET_VAR ? "=" : "by", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getValueExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setValueExpr(expr);
                            }
                        }
                );
                break;
            case LIST_APPEND:
                row.addLabel("append", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getValueExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setValueExpr(expr);
                            }
                        }
                );
                row.addLabel("to", textColor);
                row.addVarChip(
                        true,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.getVarName();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                block.setVarName(value);
                            }
                        }
                );
                break;
            case LIST_SET:
                row.addLabel("list", textColor);
                row.addVarChip(
                        true,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.getVarName();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                block.setVarName(value);
                            }
                        }
                );
                row.addLabel("[", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getIndexExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setIndexExpr(expr);
                            }
                        }
                );
                row.addLabel("]=", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getValueExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setValueExpr(expr);
                            }
                        }
                );
                break;
            case LIST_REMOVE:
                row.addLabel("remove", textColor);
                row.addVarChip(
                        true,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.getVarName();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                block.setVarName(value);
                            }
                        }
                );
                row.addLabel("[", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getIndexExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setIndexExpr(expr);
                            }
                        }
                );
                row.addLabel("]", textColor);
                break;
            case LIST_CLEAR:
                row.addLabel("clear list", textColor);
                row.addVarChip(
                        true,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.getVarName();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                block.setVarName(value);
                            }
                        }
                );
                break;
            case CALL_CUSTOM:
                row.addLabel("call", textColor);
                row.addTextChip(
                        ParamSlot.ParamKind.TEXT,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.getCustomBlockName();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                block.setCustomBlockName(value);
                            }
                        }
                );
                break;
            case BROADCAST:
                row.addLabel("broadcast", textColor);
                row.addTextChip(
                        ParamSlot.ParamKind.TEXT,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.getMessage();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                block.setMessage(value);
                            }
                        }
                );
                break;
            case LOG:
                row.addLabel("log", textColor);
                row.addCycleChip(
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                return block.getLogLevel().name();
                            }
                        },
                        new ParamSlot.ActionCallback() {
                            @Override
                            public void run() {
                                LogLevel[] levels = LogLevel.values();
                                block.setLogLevel(levels[(block.getLogLevel().ordinal() + 1) % levels.length]);
                            }
                        }
                );
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getValueExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setValueExpr(expr);
                            }
                        }
                );
                break;
            case BREAK:
                row.addLabel("break", textColor);
                break;
            case CONTINUE:
                row.addLabel("continue", textColor);
                break;
            case STOP_THREAD:
                row.addLabel("stop thread", textColor);
                break;
            case YIELD:
                row.addLabel("yield", textColor);
                break;
            case RETURN:
                row.addLabel("return", textColor);
                break;
            case SEND_CHAT:
                row.addLabel("send chat", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getValueExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setValueExpr(expr);
                            }
                        }
                );
                break;
            case RUN_COMMAND:
                row.addLabel("run cmd", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getValueExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setValueExpr(expr);
                            }
                        }
                );
                break;
            case DROP_ITEM:
                row.addLabel("drop item", textColor);
                row.addExprChip(
                        ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() {
                            @Override
                            public EditorExpr get() {
                                return block.getItemIdExpr();
                            }
                        },
                        new ParamSlot.ExprSetter() {
                            @Override
                            public void set(EditorExpr expr) {
                                block.setItemIdExpr(expr);
                            }
                        }
                );
                break;
            default:
                row.addLabel(block.getOp().name(), textColor);
                break;
        }
    }

    private static void registerSlots(
            List<ParamSlot> slots,
            List<ParamSlot> allSlots,
            List<SnapTarget> exprSnaps
    ) {
        allSlots.addAll(slots);
        for (ParamSlot slot : slots) {
            if (slot.getKind() == ParamSlot.ParamKind.EXPR_SLOT
                    || slot.getKind() == ParamSlot.ParamKind.VAR_SLOT) {
                exprSnaps.add(SnapTarget.exprReplace(slot));
            }
        }
    }
}
