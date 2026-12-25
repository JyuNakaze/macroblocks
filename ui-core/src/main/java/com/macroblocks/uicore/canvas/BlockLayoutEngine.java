package com.macroblocks.uicore.canvas;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockPart;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.InfoCatalog;
import com.macroblocks.core.ir.ReentryPolicy;
import com.macroblocks.core.ir.TriggerType;
import com.macroblocks.uicore.editor.GameIdCategory;
import com.macroblocks.uicore.model.EditorBlock;
import com.macroblocks.uicore.model.EditorCustomDef;
import com.macroblocks.uicore.model.EditorDocument;
import com.macroblocks.uicore.model.EditorExpr;
import com.macroblocks.uicore.model.EditorThread;
import com.macroblocks.uicore.model.FloatingExpr;
import com.macroblocks.uicore.model.FloatingStack;
import com.macroblocks.uicore.render.BlockShapeRenderer;
import com.macroblocks.uicore.render.IRenderContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        public final EditorCustomDef targetCustomDef;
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
            this(targetExpr, targetThread, targetBlock, null, targetParentExpr, targetSlotIndex,
                    liveText, cursor, selectAllPending, invalidInput);
        }

        public LiveEditOverlay(
                EditorExpr targetExpr,
                EditorThread targetThread,
                EditorBlock targetBlock,
                EditorCustomDef targetCustomDef,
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
            this.targetCustomDef = targetCustomDef;
            this.targetParentExpr = targetParentExpr;
            this.targetSlotIndex = targetSlotIndex;
            this.liveText = liveText == null ? "" : liveText;
            this.cursor = cursor;
            this.selectAllPending = selectAllPending;
            this.invalidInput = invalidInput;
        }

        boolean matchesSlot(EditorThread thread, EditorBlock block, EditorExpr parentExpr, int slotIndex) {
            return matchesSlot(thread, block, null, parentExpr, slotIndex);
        }

        boolean matchesSlot(EditorThread thread, EditorBlock block, EditorCustomDef customDef, EditorExpr parentExpr, int slotIndex) {
            return targetExpr == null
                    && targetSlotIndex >= 0
                    && slotIndex == targetSlotIndex
                    && thread == targetThread
                    && block == targetBlock
                    && customDef == targetCustomDef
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
    private EditorThread activeKeyCaptureThread;
    private EditorBlock activeKeyCaptureBlock;
    private EditorExpr activeKeyCaptureExpr;
    private int activeKeyCaptureSlotIndex = -1;
    private String activeKeyCapturePreview = "";
    private final List<String> activeLoopVars = new ArrayList<String>();
    private Map<String, CustomBlockDef> customDefLookup = Collections.emptyMap();

    public void setCustomDefLookup(Map<String, CustomBlockDef> lookup) {
        this.customDefLookup = lookup == null ? Collections.<String, CustomBlockDef>emptyMap() : lookup;
    }

    public void setActiveKeyCapture(EditorThread thread, EditorBlock block, EditorExpr expr, int slotIndex, String previewText) {
        this.activeKeyCaptureThread = thread;
        this.activeKeyCaptureBlock = block;
        this.activeKeyCaptureExpr = expr;
        this.activeKeyCaptureSlotIndex = slotIndex;
        this.activeKeyCapturePreview = previewText == null ? "" : previewText;
    }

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

    public static final class CustomDefLayout {
        public final EditorCustomDef customDef;
        public final Rect hatCapBounds;
        public final Rect hatHeaderBounds;
        public final List<TextSegment> labels;
        public final List<ParamSlot> paramSlots;
        public final List<BlockLayout> blocks;

        public CustomDefLayout(
                EditorCustomDef customDef,
                Rect hatCapBounds,
                Rect hatHeaderBounds,
                List<TextSegment> labels,
                List<ParamSlot> paramSlots,
                List<BlockLayout> blocks
        ) {
            this.customDef = customDef;
            this.hatCapBounds = hatCapBounds;
            this.hatHeaderBounds = hatHeaderBounds;
            this.labels = labels;
            this.paramSlots = paramSlots;
            this.blocks = blocks;
        }
    }

    public static final class LayoutSnapshot {
        public final List<ThreadLayout> threads;
        public final List<CustomDefLayout> customDefs;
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
            this(threads, Collections.<CustomDefLayout>emptyList(), floatingStacks, floatingExprs,
                    allParamSlots, statementSnapTargets, exprSnapTargets, liveEditBounds);
        }

        public LayoutSnapshot(
                List<ThreadLayout> threads,
                List<CustomDefLayout> customDefs,
                List<FloatingStackLayout> floatingStacks,
                List<FloatingExprLayout> floatingExprs,
                List<ParamSlot> allParamSlots,
                List<SnapTarget> statementSnapTargets,
                List<SnapTarget> exprSnapTargets,
                Rect liveEditBounds
        ) {
            this.threads = Collections.unmodifiableList(threads);
            this.customDefs = Collections.unmodifiableList(customDefs);
            this.floatingStacks = Collections.unmodifiableList(floatingStacks);
            this.floatingExprs = Collections.unmodifiableList(floatingExprs);
            this.allParamSlots = Collections.unmodifiableList(allParamSlots);
            this.statementSnapTargets = Collections.unmodifiableList(statementSnapTargets);
            this.exprSnapTargets = Collections.unmodifiableList(exprSnapTargets);
            this.liveEditBounds = liveEditBounds;
        }

        public Rect getContentBounds() {
            if (threads.isEmpty() && customDefs.isEmpty() && floatingStacks.isEmpty() && floatingExprs.isEmpty()) {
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
            for (CustomDefLayout cdl : customDefs) {
                minX = Math.min(minX, cdl.hatCapBounds.x);
                minY = Math.min(minY, cdl.hatCapBounds.y);
                maxX = Math.max(maxX, cdl.hatHeaderBounds.right());
                maxY = Math.max(maxY, cdl.hatHeaderBounds.bottom());
                for (BlockLayout bl : cdl.blocks) {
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
        enum ItemType { LABEL, TEXT, CYCLE, DROPDOWN, KEY_CAPTURE, EXPR }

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
        final List<com.macroblocks.core.ir.InfoCatalog.Option> dropdownOptions;
        final GameIdCategory gameIdCategory;
        final boolean acceptsAnyExpr;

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
            this(type, text, color, paramKind, slotShape, stringGetter, stringSetter, action, exprGetter, exprSetter, null, GameIdCategory.NONE, false);
        }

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
                ParamSlot.ExprSetter exprSetter,
                List<com.macroblocks.core.ir.InfoCatalog.Option> dropdownOptions
        ) {
            this(type, text, color, paramKind, slotShape, stringGetter, stringSetter, action, exprGetter, exprSetter, dropdownOptions, GameIdCategory.NONE, false);
        }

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
                ParamSlot.ExprSetter exprSetter,
                List<com.macroblocks.core.ir.InfoCatalog.Option> dropdownOptions,
                GameIdCategory gameIdCategory
        ) {
            this(type, text, color, paramKind, slotShape, stringGetter, stringSetter, action, exprGetter, exprSetter, dropdownOptions, gameIdCategory, false);
        }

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
                ParamSlot.ExprSetter exprSetter,
                List<com.macroblocks.core.ir.InfoCatalog.Option> dropdownOptions,
                GameIdCategory gameIdCategory,
                boolean acceptsAnyExpr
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
            this.dropdownOptions = dropdownOptions;
            this.gameIdCategory = gameIdCategory == null ? GameIdCategory.NONE : gameIdCategory;
            this.acceptsAnyExpr = acceptsAnyExpr;
        }
    }

    private final class RowBuilder {
        final IRenderContext rc;
        final EditorThread ownerThread;
        final EditorBlock ownerBlock;
        final EditorCustomDef ownerCustomDef;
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
            this(rc, ownerThread, ownerBlock, null, startX, minRowH, minWidth, registerNestedExprSlots);
        }

        RowBuilder(
                IRenderContext rc,
                EditorThread ownerThread,
                EditorBlock ownerBlock,
                EditorCustomDef ownerCustomDef,
                int startX,
                int minRowH,
                int minWidth,
                boolean registerNestedExprSlots
        ) {
            this.rc = rc;
            this.ownerThread = ownerThread;
            this.ownerBlock = ownerBlock;
            this.ownerCustomDef = ownerCustomDef;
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

        void addCompactActionChip(
                final String symbol,
                ParamSlot.ActionCallback onClick
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.CYCLE,
                    symbol,
                    0,
                    ParamSlot.ParamKind.COMPACT_ACTION,
                    ParamSlot.SlotShape.RECT,
                    new ParamSlot.StringGetter() {
                        @Override public String get() { return symbol; }
                    },
                    null,
                    onClick,
                    null,
                    null
            ));
        }

        void addDropdownChip(
                List<com.macroblocks.core.ir.InfoCatalog.Option> options,
                ParamSlot.StringGetter getter,
                ParamSlot.StringSetter setter
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.DROPDOWN,
                    null,
                    0,
                    ParamSlot.ParamKind.DROPDOWN,
                    ParamSlot.SlotShape.RECT,
                    getter,
                    setter,
                    null,
                    null,
                    null,
                    options
            ));
        }

        void addKeyCaptureChip(
                ParamSlot.StringGetter getter,
                ParamSlot.StringSetter setter
        ) {
            items.add(new RowItemSpec(
                    RowItemSpec.ItemType.KEY_CAPTURE,
                    null,
                    0,
                    ParamSlot.ParamKind.KEY_CAPTURE,
                    ParamSlot.SlotShape.RECT,
                    getter,
                    setter,
                    null,
                    null,
                    null
            ));
        }

        void addExprChip(
                ParamSlot.SlotShape expectedShape,
                ParamSlot.ExprGetter getter,
                ParamSlot.ExprSetter setter
        ) {
            addExprChip(expectedShape, GameIdCategory.NONE, getter, setter);
        }

        void addExprChip(
                ParamSlot.SlotShape expectedShape,
                GameIdCategory gameIdCategory,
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
                    setter,
                    null,
                    gameIdCategory,
                    false
            ));
        }

        void addAnyExprChip(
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
                    setter,
                    null,
                    GameIdCategory.NONE,
                    true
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
                            && activeLiveEdit.matchesSlot(ownerThread, ownerBlock, ownerCustomDef, null, mySlotIndex);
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
                            ownerCustomDef,
                            null,
                            mySlotIndex,
                            editingThisSlot,
                            item.stringGetter,
                            item.stringSetter,
                            null,
                            null,
                            null,
                            null,
                            InfoCatalog.BadgeKind.ENUM,
                            GameIdCategory.NONE
                    ));
                    cursorX += w + BLOCK_ITEM_GAP;
                } else if (item.type == RowItemSpec.ItemType.CYCLE) {
                    int mySlotIndex = rowSlotIndex++;
                    String display = item.stringGetter.get();
                    int w = item.paramKind == ParamSlot.ParamKind.COMPACT_ACTION
                            ? EXPR_BASE_HEIGHT
                            : Math.max(30, rc.measureTextWidth(display) + 12);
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
                } else if (item.type == RowItemSpec.ItemType.DROPDOWN) {
                    int mySlotIndex = rowSlotIndex++;
                    List<com.macroblocks.core.ir.InfoCatalog.Option> opts = item.dropdownOptions == null
                            ? Collections.<com.macroblocks.core.ir.InfoCatalog.Option>emptyList()
                            : item.dropdownOptions;
                    com.macroblocks.core.ir.InfoCatalog.Option current =
                            com.macroblocks.core.ir.InfoCatalog.findOption(opts, item.stringGetter.get());
                    boolean hasBadge = current != null
                            && current.badge != com.macroblocks.core.ir.InfoCatalog.BadgeKind.ENUM;
                    String label = current == null ? "..." : current.label;
                    int w = Math.max(32, 3 + (hasBadge ? 13 : 0) + rc.measureTextWidth(label) + 4 + 5 + 4);
                    int h = EXPR_BASE_HEIGHT;
                    int chipY = rowY + (finalRowH - h) / 2;
                    Rect rect = new Rect(cursorX, chipY, w, h);
                    slots.add(new ParamSlot(
                            rect,
                            ParamSlot.ParamKind.DROPDOWN,
                            ParamSlot.SlotShape.RECT,
                            false,
                            false,
                            ownerThread,
                            ownerBlock,
                            null,
                            mySlotIndex,
                            false,
                            item.stringGetter,
                            item.stringSetter,
                            null,
                            null,
                            null,
                            opts,
                            current == null ? com.macroblocks.core.ir.InfoCatalog.BadgeKind.ENUM : current.badge
                    ));
                    cursorX += w + BLOCK_ITEM_GAP;
                } else if (item.type == RowItemSpec.ItemType.KEY_CAPTURE) {
                    int mySlotIndex = rowSlotIndex++;
                    boolean capturing = registerNestedExprSlots
                            && activeKeyCaptureExpr == null
                            && activeKeyCaptureSlotIndex == mySlotIndex
                            && (ownerBlock != null
                                ? activeKeyCaptureBlock == ownerBlock
                                : (activeKeyCaptureBlock == null && activeKeyCaptureThread == ownerThread));
                    String raw = item.stringGetter.get();
                    String display = capturing
                            ? (activeKeyCapturePreview.isEmpty() ? "请按键..." : activeKeyCapturePreview)
                            : ((raw == null || raw.isEmpty()) ? "未设置" : raw);
                    int w = Math.max(34, rc.measureTextWidth(display) + 12);
                    int h = EXPR_BASE_HEIGHT;
                    int chipY = rowY + (finalRowH - h) / 2;
                    Rect rect = new Rect(cursorX, chipY, w, h);
                    slots.add(new ParamSlot(
                            rect,
                            ParamSlot.ParamKind.KEY_CAPTURE,
                            ParamSlot.SlotShape.RECT,
                            false,
                            false,
                            ownerThread,
                            ownerBlock,
                            null,
                            mySlotIndex,
                            capturing,
                            item.stringGetter,
                            item.stringSetter,
                            null,
                            null,
                            null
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
                            item.acceptsAnyExpr,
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
                            null,
                            Collections.<InfoCatalog.Option>emptyList(),
                            InfoCatalog.BadgeKind.ENUM,
                            item.gameIdCategory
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
            List<CustomDefLayout> customDefLayouts = new ArrayList<CustomDefLayout>();
            List<FloatingStackLayout> floatingLayouts = new ArrayList<FloatingStackLayout>();
            List<FloatingExprLayout> floatingExprLayouts = new ArrayList<FloatingExprLayout>();
            List<ParamSlot> allSlots = new ArrayList<ParamSlot>();
            List<SnapTarget> stmtSnaps = new ArrayList<SnapTarget>();
            List<SnapTarget> exprSnaps = new ArrayList<SnapTarget>();

            Map<String, CustomBlockDef> prevLookup = this.customDefLookup;
            Map<String, CustomBlockDef> mergedLookup = new HashMap<String, CustomBlockDef>(prevLookup);
            if (document != null) {
                for (CustomBlockDef c : document.getCustomBlocks()) {
                    mergedLookup.put(c.getName(), c);
                }
                for (EditorCustomDef ed : document.getCustomDefs()) {
                    mergedLookup.put(ed.getName(), ed.toCustomBlockDef());
                }
            }
            this.customDefLookup = mergedLookup;

            try {
                if (document != null) {
                    for (EditorThread thread : document.getThreads()) {
                        threadLayouts.add(layoutThread(thread, rc, allSlots, stmtSnaps, exprSnaps));
                    }
                    for (EditorCustomDef customDef : document.getCustomDefs()) {
                        customDefLayouts.add(layoutCustomDef(customDef, rc, allSlots, stmtSnaps, exprSnaps));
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
            } finally {
                this.customDefLookup = prevLookup;
            }
            return new LayoutSnapshot(
                    threadLayouts,
                    customDefLayouts,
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
            this.activeLoopVars.clear();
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

    public CustomDefLayout layoutCustomDefPreview(EditorCustomDef customDef, IRenderContext rc) {
        int headerY = HAT_CAP_HEIGHT;
        RowBuilder row = new RowBuilder(rc, null, null, customDef, 0, HAT_HEADER_HEIGHT, MIN_BLOCK_WIDTH, false);
        populateCustomDefRow(row, customDef);
        row.layoutAt(headerY, null, null);
        int hatW = Math.max(MIN_BLOCK_WIDTH, row.finalWidth);
        Rect capBounds = new Rect(0, 0, Math.min(116, Math.max(44, hatW - 20)), HAT_CAP_HEIGHT);
        Rect headerBounds = new Rect(0, headerY, hatW, row.finalRowH);
        return new CustomDefLayout(customDef, capBounds, headerBounds, row.labels, row.slots, Collections.<BlockLayout>emptyList());
    }

    private CustomDefLayout layoutCustomDef(
            final EditorCustomDef customDef,
            IRenderContext rc,
            List<ParamSlot> allSlots,
            List<SnapTarget> stmtSnaps,
            List<SnapTarget> exprSnaps
    ) {
        int x = (int) Math.round(customDef.getX());
        int y = (int) Math.round(customDef.getY());
        int headerY = y + HAT_CAP_HEIGHT;

        RowBuilder row = new RowBuilder(rc, null, null, customDef, x, HAT_HEADER_HEIGHT, MIN_BLOCK_WIDTH, true);
        populateCustomDefRow(row, customDef);
        row.layoutAt(headerY, allSlots, exprSnaps);

        int hatW = Math.max(MIN_BLOCK_WIDTH, row.finalWidth);
        Rect capBounds = new Rect(x, y, Math.min(116, Math.max(44, hatW - 20)), HAT_CAP_HEIGHT);
        Rect headerBounds = new Rect(x, headerY, hatW, row.finalRowH);
        registerSlots(row.slots, allSlots, exprSnaps);

        List<String> addedParams = customDef.getParamNames();
        activeLoopVars.addAll(addedParams);
        List<BlockLayout> blockLayouts = new ArrayList<BlockLayout>();
        try {
            int bodyStartY = headerBounds.bottom() + BLOCK_GAP;
            layoutBlockList(
                    null,
                    null,
                    null,
                    customDef.getBody(),
                    x,
                    bodyStartY,
                    MIN_BLOCK_WIDTH,
                    rc,
                    blockLayouts,
                    allSlots,
                    stmtSnaps,
                    exprSnaps
            );
        } finally {
            for (int i = 0; i < addedParams.size(); i++) {
                if (!activeLoopVars.isEmpty()) {
                    activeLoopVars.remove(activeLoopVars.size() - 1);
                }
            }
        }
        return new CustomDefLayout(customDef, capBounds, headerBounds, row.labels, row.slots, blockLayouts);
    }

    private void populateCustomDefRow(RowBuilder row, final EditorCustomDef customDef) {
        List<CustomBlockPart> parts = customDef.getSignatureParts();
        if (parts.isEmpty()) {
            row.addLabel(customDef.getName(), 0xFFFFFFFF);
            return;
        }
        for (int i = 0; i < parts.size(); i++) {
            final int partIdx = i;
            CustomBlockPart part = parts.get(i);
            if (part.getKind() == CustomBlockPart.Kind.PARAM) {
                row.addLocalVarSourceChip(
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                List<CustomBlockPart> list = customDef.getSignatureParts();
                                return partIdx < list.size() ? list.get(partIdx).getText() : "p";
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) {
                                customDef.renameParam(partIdx, value);
                            }
                        }
                );
            } else {
                row.addLabel(part.getText(), 0xFFFFFFFF);
            }
        }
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
        row.addDropdownChip(
                com.macroblocks.core.ir.InfoCatalog.getTriggerTypeOptions(),
                new ParamSlot.StringGetter() {
                    @Override
                    public String get() {
                        return thread.getTriggerType().name();
                    }
                },
                new ParamSlot.StringSetter() {
                    @Override
                    public void set(String value) {
                        if (value != null && !value.isEmpty()) {
                            thread.setTriggerType(TriggerType.valueOf(value));
                        }
                    }
                }
        );

        if (thread.getTriggerType() == TriggerType.HOTKEY) {
            row.addKeyCaptureChip(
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

        row.addDropdownChip(
                com.macroblocks.core.ir.InfoCatalog.getReentryPolicyOptions(),
                new ParamSlot.StringGetter() {
                    @Override
                    public String get() {
                        return thread.getReentryPolicy().name();
                    }
                },
                new ParamSlot.StringSetter() {
                    @Override
                    public void set(String value) {
                        if (value != null && !value.isEmpty()) {
                            thread.setReentryPolicy(ReentryPolicy.valueOf(value));
                        }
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
        boolean pushedLoopVar = false;
        if (block.getOp() == BlockOp.FOR) {
            String lv = (block.getVarName() == null || block.getVarName().trim().isEmpty())
                    ? "i"
                    : block.getVarName().trim();
            activeLoopVars.add(lv);
            pushedLoopVar = true;
        }
        int doHeight;
        try {
            doHeight = layoutBlockList(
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
        } finally {
            if (pushedLoopVar && !activeLoopVars.isEmpty()) {
                activeLoopVars.remove(activeLoopVars.size() - 1);
            }
        }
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
        if (expr.getOp() == ExprOp.CONCAT) {
            maxChild = Math.max(maxChild, EXPR_BASE_HEIGHT);
            for (EditorExpr p : expr.getParts()) {
                if (p != null) {
                    maxChild = Math.max(maxChild, computeExprHeight(p));
                }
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
            case INFO_BARITONE_RUNNING:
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
        int leftPad = (actualShape == ParamSlot.SlotShape.CAPSULE && expr.getOp() == ExprOp.MATH_UNARY)
                ? Math.max(pad, h / 2 + 1)
                : pad;
        int cursorX = x + leftPad;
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
                String varNameRaw = (expr.getName() == null || expr.getName().isEmpty()) ? "var" : expr.getName();
                boolean isYellowLoop = expr.isLocalLoopVar()
                        || (expr.getName() != null && activeLoopVars.contains(expr.getName()));
                int varFill = isYellowLoop ? 0xFFD97706 : fill;
                int varBorder = isYellowLoop ? brightenOrDarkenBorder(varFill) : border;
                if (editingSelf) {
                    String txt = activeLiveEdit.liveText;
                    int w = Math.max(28, rc.measureTextWidth(txt) + pad * 2);
                    int eFill = activeLiveEdit.invalidInput ? 0xFFDC2626 : varFill;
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
                int w = Math.max(28, rc.measureTextWidth(varNameRaw) + pad * 2);
                labels.add(new TextSegment(x + (w - rc.measureTextWidth(varNameRaw)) / 2, textY, varNameRaw, textColor));
                return new ExprLayout(expr, new Rect(x, y, w, h), ParamSlot.SlotShape.CAPSULE, varFill, varBorder, labels, children, ownSlots);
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
                cursorX = addKeyCaptureSlot(
                        expr,
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                if (expr.getKeyCombo() != null && !expr.getKeyCombo().trim().isEmpty()) {
                                    return expr.getKeyCombo();
                                }
                                if (expr.getLogicalKey() != null) {
                                    return expr.getLogicalKey().name();
                                }
                                return "W";
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                expr.setKeyCombo(value);
                                expr.setLogicalKey(null);
                            }
                        },
                        cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots
                );
                String p2 = "down";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2);
                break;
            }
            case INFO_PLAYER:
            case INFO_NAV:
            case INFO_PLAYER_STATE:
            case INFO_HAND:
            case INFO_WORLD:
            case INFO_CLIENT_STATE: {
                String prefix = aggregatedPrefix(expr.getOp());
                labels.add(new TextSegment(cursorX, textY, prefix, textColor));
                cursorX += rc.measureTextWidth(prefix) + 4;
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
                break;
            }
            case INFO_EFFECT: {
                String p1 = "effect";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getItemIdExpr(), ParamSlot.SlotShape.CAPSULE, false, GameIdCategory.EFFECT, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getItemIdExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setItemIdExpr(c); } });
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
                break;
            }
            case INFO_HAS_EFFECT: {
                String p1 = "has effect";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getItemIdExpr(), ParamSlot.SlotShape.CAPSULE, false, GameIdCategory.EFFECT, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getItemIdExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setItemIdExpr(c); } });
                cursorX -= 4;
                break;
            }
            case INFO_ARMOR: {
                String p1 = "armor";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addSecondaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
                break;
            }
            case INFO_SLOT: {
                String p1 = "slot";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addSecondaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX = addNestedExprSlot(expr.getIndexExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getIndexExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setIndexExpr(c); } });
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
                break;
            }
            case INFO_ITEM: {
                String p1 = "item";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getItemIdExpr(), ParamSlot.SlotShape.CAPSULE, false, GameIdCategory.ITEM, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getItemIdExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setItemIdExpr(c); } });
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
                break;
            }
            case INFO_TARGET: {
                String p1 = "target";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                String p2 = "距离";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2) + 4;
                cursorX = addNestedExprSlot(expr.getMaxDistanceExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getMaxDistanceExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setMaxDistanceExpr(c); } });
                cursorX -= 4;
                break;
            }
            case INFO_BLOCK_AT: {
                String p1 = "block at";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getLeft(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
                break;
            }
            case INFO_BLOCK_STATE: {
                String p1 = "block at";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getLeft(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                String p2 = "is";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2) + 4;
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
                break;
            }
            case INFO_FIND_BLOCK: {
                String p1 = "find block";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getItemIdExpr(), ParamSlot.SlotShape.CAPSULE, false, GameIdCategory.BLOCK, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getItemIdExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setItemIdExpr(c); } });
                String p2 = "半径";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2) + 4;
                cursorX = addNestedExprSlot(expr.getMaxDistanceExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getMaxDistanceExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setMaxDistanceExpr(c); } });
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
                break;
            }
            case INFO_NEAREST_ENTITY:
            case INFO_NEAREST_ENTITY_STATE: {
                String p1 = "nearest";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addSecondaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                String p2 = "半径";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2) + 4;
                cursorX = addNestedExprSlot(expr.getMaxDistanceExpr(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getMaxDistanceExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setMaxDistanceExpr(c); } });
                cursorX = addPrimaryInfoDropdown(expr, cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots);
                cursorX -= 4;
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
            case RANDOM_RANGE: {
                String p1 = "random";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getLeft(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                String p2 = "to";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2) + 4;
                cursorX = addNestedExprSlot(expr.getRight(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getRight(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setRight(c); } });
                cursorX -= 4;
                break;
            }
            case MIN:
            case MAX: {
                String p1 = expr.getOp() == ExprOp.MIN ? "min of" : "max of";
                labels.add(new TextSegment(cursorX, textY, p1, textColor));
                cursorX += rc.measureTextWidth(p1) + 4;
                cursorX = addNestedExprSlot(expr.getLeft(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                String p2 = "and";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2) + 4;
                cursorX = addNestedExprSlot(expr.getRight(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getRight(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setRight(c); } });
                cursorX -= 4;
                break;
            }
            case MATH_UNARY: {
                cursorX = addDropdownSlot(
                        expr,
                        com.macroblocks.core.ir.InfoCatalog.getMathUnaryOptions(),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String cur = expr.getInfoProp();
                                return (cur == null || cur.isEmpty()) ? "ABS" : cur;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) {
                                expr.setInfoProp(value);
                            }
                        },
                        cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots
                );
                String p2 = "of";
                labels.add(new TextSegment(cursorX, textY, p2, textColor));
                cursorX += rc.measureTextWidth(p2) + 4;
                cursorX = addNestedExprSlot(expr.getLeft(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                cursorX -= 4;
                break;
            }
            case VEC3_UNARY: {
                cursorX = addNestedExprSlot(expr.getLeft(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                cursorX = addDropdownSlot(
                        expr,
                        com.macroblocks.core.ir.InfoCatalog.getVec3UnaryOptions(),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String cur = expr.getInfoProp();
                                return (cur == null || cur.isEmpty()) ? "LENGTH" : cur;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) {
                                expr.setInfoProp(value);
                            }
                        },
                        cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots
                );
                cursorX -= 4;
                break;
            }
            case VEC3_BINARY: {
                cursorX = addNestedExprSlot(expr.getLeft(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                cursorX = addDropdownSlot(
                        expr,
                        com.macroblocks.core.ir.InfoCatalog.getVec3BinaryOptions(),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String cur = expr.getInfoProp();
                                return (cur == null || cur.isEmpty()) ? "DOT" : cur;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) {
                                expr.setInfoProp(value);
                            }
                        },
                        cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots
                );
                cursorX = addNestedExprSlot(expr.getRight(), ParamSlot.SlotShape.CAPSULE, false, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getRight(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setRight(c); } });
                cursorX -= 4;
                break;
            }
            case FIND_HOTBAR_SLOT:
            case FIND_INVENTORY_SLOT: {
                String lbl = expr.getOp() == ExprOp.FIND_HOTBAR_SLOT ? "hotbar" : "inv";
                labels.add(new TextSegment(cursorX, textY, lbl, textColor));
                cursorX += rc.measureTextWidth(lbl) + 4;
                cursorX = addNestedExprSlot(expr.getItemIdExpr(), ParamSlot.SlotShape.CAPSULE, false, GameIdCategory.ITEM, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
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
            case CONCAT: {
                final List<EditorExpr> parts = expr.getParts();
                if (parts.isEmpty()) {
                    parts.add(expr.getLeft() != null ? expr.getLeft() : EditorExpr.string(""));
                    parts.add(expr.getRight() != null ? expr.getRight() : EditorExpr.string(""));
                }
                String prefix = "text";
                labels.add(new TextSegment(cursorX, textY, prefix, textColor));
                cursorX += rc.measureTextWidth(prefix) + 4;
                for (int idx = 0; idx < parts.size(); idx++) {
                    final int partIndex = idx;
                    cursorX = addNestedExprSlot(
                            parts.get(partIndex),
                            ParamSlot.SlotShape.CAPSULE,
                            true,
                            GameIdCategory.NONE,
                            cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                            new ParamSlot.ExprGetter() {
                                @Override public EditorExpr get() {
                                    return partIndex < parts.size() ? parts.get(partIndex) : null;
                                }
                            },
                            new ParamSlot.ExprSetter() {
                                @Override public void set(EditorExpr c) {
                                    if (partIndex < parts.size()) {
                                        parts.set(partIndex, c);
                                    }
                                }
                            }
                    );
                }
                if (parts.size() > 2) {
                    cursorX = addCompactActionSlot(
                            expr, "-",
                            new ParamSlot.ActionCallback() {
                                @Override public void run() {
                                    if (parts.size() > 2) {
                                        parts.remove(parts.size() - 1);
                                    }
                                }
                            },
                            cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots
                    );
                }
                cursorX = addCompactActionSlot(
                        expr, "+",
                        new ParamSlot.ActionCallback() {
                            @Override public void run() {
                                parts.add(EditorExpr.string(""));
                            }
                        },
                        cursorX, y, h, rc, ownerThread, ownerBlock, ownSlots, allSlots
                );
                cursorX -= 4;
                break;
            }
            case ADD:
            case SUB:
            case MUL:
            case DIV:
            case MOD:
            case POW:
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
                boolean isEq = expr.getOp() == ExprOp.EQ || expr.getOp() == ExprOp.NEQ;
                GameIdCategory leftGameIdCat = isEq ? inferSiblingGameIdCategory(expr.getRight()) : GameIdCategory.NONE;
                GameIdCategory rightGameIdCat = isEq ? inferSiblingGameIdCategory(expr.getLeft()) : GameIdCategory.NONE;
                ParamSlot.SlotShape childShape = boolLogic
                        ? ParamSlot.SlotShape.DIAMOND
                        : ParamSlot.SlotShape.CAPSULE;
                cursorX = addNestedExprSlot(expr.getLeft(), childShape, isComparison, leftGameIdCat, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return expr.getLeft(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr c) { expr.setLeft(c); } });
                String opSym = binaryLabel(expr.getOp());
                labels.add(new TextSegment(cursorX, textY, opSym, textColor));
                cursorX += rc.measureTextWidth(opSym) + 4;
                cursorX = addNestedExprSlot(expr.getRight(), childShape, isComparison, rightGameIdCat, cursorX, y, h, rc, ownerThread, ownerBlock, expr, children, ownSlots, allSlots, exprSnaps,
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
        boolean endsWithDropdown = false;
        if (actualShape == ParamSlot.SlotShape.CAPSULE && !ownSlots.isEmpty()) {
            for (ParamSlot s : ownSlots) {
                if ((s.getKind() == ParamSlot.ParamKind.DROPDOWN
                        || s.getKind() == ParamSlot.ParamKind.COMPACT_ACTION)
                        && s.getBounds().right() == cursorX) {
                    endsWithDropdown = true;
                    break;
                }
            }
        }
        int rightPad = endsWithDropdown ? Math.max(pad, h / 2 + 1) : pad;
        int totalW = Math.max(minW, (cursorX - x) + rightPad);
        return new ExprLayout(expr, new Rect(x, y, totalW, h), actualShape, fill, border, labels, children, ownSlots);
    }

    private static String aggregatedPrefix(ExprOp op) {
        switch (op) {
            case INFO_PLAYER: return "player";
            case INFO_NAV: return "nav";
            case INFO_PLAYER_STATE: return "player state";
            case INFO_HAND: return "hand";
            case INFO_WORLD: return "world";
            case INFO_CLIENT_STATE: return "client";
            default: return op.name();
        }
    }

    private int addPrimaryInfoDropdown(
            final EditorExpr expr,
            int cursorX,
            int parentY,
            int parentH,
            IRenderContext rc,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            List<ParamSlot> ownSlots,
            List<ParamSlot> allSlots
    ) {
        final List<InfoCatalog.Option> options = InfoCatalog.getPrimaryOptions(expr.getOp());
        return addDropdownSlot(
                expr,
                options,
                new ParamSlot.StringGetter() {
                    @Override
                    public String get() {
                        String cur = expr.getInfoProp();
                        return (cur == null || cur.isEmpty()) ? InfoCatalog.defaultPrimaryKey(expr.getOp()) : cur;
                    }
                },
                new ParamSlot.StringSetter() {
                    @Override
                    public void set(String value) {
                        expr.setInfoProp(value);
                    }
                },
                cursorX, parentY, parentH, rc, ownerThread, ownerBlock, ownSlots, allSlots
        );
    }

    private int addSecondaryInfoDropdown(
            final EditorExpr expr,
            int cursorX,
            int parentY,
            int parentH,
            IRenderContext rc,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            List<ParamSlot> ownSlots,
            List<ParamSlot> allSlots
    ) {
        final List<InfoCatalog.Option> options = InfoCatalog.getSecondaryOptions(expr.getOp());
        return addDropdownSlot(
                expr,
                options,
                new ParamSlot.StringGetter() {
                    @Override
                    public String get() {
                        String cur = expr.getInfoTarget();
                        return (cur == null || cur.isEmpty()) ? InfoCatalog.defaultSecondaryKey(expr.getOp()) : cur;
                    }
                },
                new ParamSlot.StringSetter() {
                    @Override
                    public void set(String value) {
                        expr.setInfoTarget(value);
                    }
                },
                cursorX, parentY, parentH, rc, ownerThread, ownerBlock, ownSlots, allSlots
        );
    }

    private int addDropdownSlot(
            final EditorExpr ownerExpr,
            final List<InfoCatalog.Option> options,
            final ParamSlot.StringGetter getter,
            final ParamSlot.StringSetter setter,
            int cursorX,
            int parentY,
            int parentH,
            IRenderContext rc,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            List<ParamSlot> ownSlots,
            List<ParamSlot> allSlots
    ) {
        int slotIdx = ownSlots.size();
        InfoCatalog.Option current = InfoCatalog.findOption(options, getter.get());
        boolean hasBadge = current != null && current.badge != InfoCatalog.BadgeKind.ENUM;
        String label = current == null ? "..." : current.label;
        int w = Math.max(32, 3 + (hasBadge ? 13 : 0) + rc.measureTextWidth(label) + 4 + 5 + 4);
        int ch = EXPR_BASE_HEIGHT;
        int cy = parentY + (parentH - ch) / 2;
        ParamSlot slot = new ParamSlot(
                new Rect(cursorX, cy, w, ch),
                ParamSlot.ParamKind.DROPDOWN,
                ParamSlot.SlotShape.RECT,
                false,
                false,
                ownerThread,
                ownerBlock,
                ownerExpr,
                slotIdx,
                false,
                getter,
                setter,
                null,
                null,
                null,
                options,
                current == null ? InfoCatalog.BadgeKind.ENUM : current.badge
        );
        ownSlots.add(slot);
        if (allSlots != null) {
            allSlots.add(slot);
        }
        return cursorX + w + 4;
    }

    private int addCompactActionSlot(
            final EditorExpr ownerExpr,
            final String symbol,
            final ParamSlot.ActionCallback action,
            int cursorX,
            int parentY,
            int parentH,
            IRenderContext rc,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            List<ParamSlot> ownSlots,
            List<ParamSlot> allSlots
    ) {
        int slotIdx = ownSlots.size();
        int size = EXPR_BASE_HEIGHT;
        int cy = parentY + (parentH - size) / 2;
        ParamSlot slot = new ParamSlot(
                new Rect(cursorX, cy, size, size),
                ParamSlot.ParamKind.COMPACT_ACTION,
                ParamSlot.SlotShape.RECT,
                false,
                false,
                ownerThread,
                ownerBlock,
                ownerExpr,
                slotIdx,
                false,
                new ParamSlot.StringGetter() {
                    @Override public String get() { return symbol; }
                },
                null,
                null,
                null,
                action
        );
        ownSlots.add(slot);
        if (allSlots != null) {
            allSlots.add(slot);
        }
        return cursorX + size + 4;
    }

    private int addKeyCaptureSlot(
            final EditorExpr ownerExpr,
            final ParamSlot.StringGetter getter,
            final ParamSlot.StringSetter setter,
            int cursorX,
            int parentY,
            int parentH,
            IRenderContext rc,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            List<ParamSlot> ownSlots,
            List<ParamSlot> allSlots
    ) {
        int slotIdx = ownSlots.size();
        boolean capturing = allSlots != null
                && activeKeyCaptureExpr == ownerExpr
                && activeKeyCaptureSlotIndex == slotIdx;
        String raw = getter.get();
        String display = capturing
                ? (activeKeyCapturePreview.isEmpty() ? "请按键..." : activeKeyCapturePreview)
                : ((raw == null || raw.isEmpty()) ? "未设置" : raw);
        int w = Math.max(34, rc.measureTextWidth(display) + 12);
        int ch = EXPR_BASE_HEIGHT;
        int cy = parentY + (parentH - ch) / 2;
        ParamSlot slot = new ParamSlot(
                new Rect(cursorX, cy, w, ch),
                ParamSlot.ParamKind.KEY_CAPTURE,
                ParamSlot.SlotShape.RECT,
                false,
                false,
                ownerThread,
                ownerBlock,
                ownerExpr,
                slotIdx,
                capturing,
                getter,
                setter,
                null,
                null,
                null
        );
        ownSlots.add(slot);
        if (allSlots != null) {
            allSlots.add(slot);
        }
        return cursorX + w + 4;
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

    private static GameIdCategory inferSiblingGameIdCategory(EditorExpr sibling) {
        if (sibling == null) {
            return GameIdCategory.NONE;
        }
        String prop = sibling.getInfoProp();
        switch (sibling.getOp()) {
            case INFO_HAND:
                if ("MAIN_ITEM".equals(prop) || "OFF_ITEM".equals(prop)) {
                    return GameIdCategory.ITEM;
                }
                return GameIdCategory.NONE;
            case INFO_ARMOR:
            case INFO_SLOT:
                if ("ITEM_ID".equals(prop)) {
                    return GameIdCategory.ITEM;
                }
                return GameIdCategory.NONE;
            case GET_TARGETED_BLOCK:
                return GameIdCategory.BLOCK;
            case INFO_TARGET:
                if ("BLOCK_ID".equals(prop)) {
                    return GameIdCategory.BLOCK;
                }
                if ("ENTITY_ID".equals(prop)) {
                    return GameIdCategory.ENTITY;
                }
                return GameIdCategory.NONE;
            case INFO_BLOCK_AT:
                if ("BLOCK_ID".equals(prop)) {
                    return GameIdCategory.BLOCK;
                }
                return GameIdCategory.NONE;
            case INFO_NEAREST_ENTITY:
                if ("TYPE_ID".equals(prop)) {
                    return GameIdCategory.ENTITY;
                }
                return GameIdCategory.NONE;
            default:
                return GameIdCategory.NONE;
        }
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
        return addNestedExprSlot(
                child, shape, acceptsAnyExpr, GameIdCategory.NONE,
                cursorX, parentY, parentH, rc, ownerThread, ownerBlock,
                ownerParentExpr, children, ownSlots, allSlots, exprSnaps, getter, setter
        );
    }

    private int addNestedExprSlot(
            EditorExpr child,
            ParamSlot.SlotShape shape,
            boolean acceptsAnyExpr,
            GameIdCategory gameIdCategory,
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
                null,
                Collections.<InfoCatalog.Option>emptyList(),
                InfoCatalog.BadgeKind.ENUM,
                gameIdCategory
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
            case INFO_BARITONE_RUNNING: return "baritone 运行中";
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
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.logicalKeyZhOptions(),
                        new ParamSlot.StringGetter() {
                            @Override
                            public String get() {
                                LogicalKey k = block.getLogicalKey();
                                return k == null ? LogicalKey.FORWARD.name() : k.name();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override
                            public void set(String value) {
                                block.setLogicalKey(LogicalKey.fromString(value));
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
            case KEY_ACTION:
                row.addLabel("key", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.logicalKeyZhOptions(),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                LogicalKey k = block.getLogicalKey();
                                return k == null ? LogicalKey.FORWARD.name() : k.name();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) {
                                block.setLogicalKey(LogicalKey.fromString(value));
                            }
                        }
                );
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.KEY_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.KEY_ACTION) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case RAW_KEY:
                row.addLabel("raw key", textColor);
                row.addKeyCaptureChip(
                        new ParamSlot.StringGetter() {
                            @Override public String get() { return block.getKeyCombo(); }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setKeyCombo(value); }
                        }
                );
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.RAW_KEY),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.RAW_KEY) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case MOUSE_ACTION:
                row.addLabel("mouse", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getSecondaryOptions(BlockOp.MOUSE_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String t = block.getActionTarget();
                                return t == null ? com.macroblocks.core.ir.ActionCatalog.defaultSecondaryKey(BlockOp.MOUSE_ACTION) : t;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionTarget(value); }
                        }
                );
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.MOUSE_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.MOUSE_ACTION) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case MOUSE_MOVE:
                row.addLabel("mouse move", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getYawExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setYawExpr(e); } });
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getPitchExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setPitchExpr(e); } });
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.MOUSE_MOVE),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.MOUSE_MOVE) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case LOOK_ACTION:
                row.addLabel("look", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.LOOK_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.LOOK_ACTION) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                row.addLabel("yaw", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getYawExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setYawExpr(e); } });
                row.addLabel("pitch", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getPitchExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setPitchExpr(e); } });
                row.addLabel("ticks", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getDurationTicksExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setDurationTicksExpr(e); } });
                break;
            case LOOK_AT:
                row.addLabel("look at", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getTargetPosExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setTargetPosExpr(e); } });
                row.addLabel("ticks", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getDurationTicksExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setDurationTicksExpr(e); } });
                break;
            case CAMERA_VIEW:
                row.addLabel("camera", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.CAMERA_VIEW),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.CAMERA_VIEW) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case MOVE_SLOT:
                row.addLabel("move slot", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.slotRegionOptions(),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                return block.getActionTarget() == null ? "PLAYER" : block.getActionTarget();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionTarget(value); }
                        }
                );
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getSlotExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setSlotExpr(e); } });
                row.addLabel("->", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.slotRegionOptions(),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                return block.getSecondaryTarget() == null ? "PLAYER" : block.getSecondaryTarget();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setSecondaryTarget(value); }
                        }
                );
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getToSlotExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setToSlotExpr(e); } });
                row.addLabel("数量", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getCountExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setCountExpr(e); } });
                break;
            case QUICK_MOVE_SLOT:
                row.addLabel("quick move from", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.slotRegionOptions(),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                return block.getActionTarget() == null ? "CONTAINER" : block.getActionTarget();
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionTarget(value); }
                        }
                );
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getSlotExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setSlotExpr(e); } });
                break;
            case HAND_ACTION:
                row.addLabel("hand", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.HAND_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.HAND_ACTION) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case INTERACT_BLOCK:
                row.addLabel("block", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getSecondaryOptions(BlockOp.INTERACT_BLOCK),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String a = block.getActionTarget();
                                return a == null ? com.macroblocks.core.ir.ActionCatalog.defaultSecondaryKey(BlockOp.INTERACT_BLOCK) : a;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionTarget(value); }
                        }
                );
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getTargetPosExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setTargetPosExpr(e); } });
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.INTERACT_BLOCK),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.INTERACT_BLOCK) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case INTERACT_ENTITY:
                row.addLabel("interact entity", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getSecondaryOptions(BlockOp.INTERACT_ENTITY),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String t = block.getActionTarget();
                                return t == null ? com.macroblocks.core.ir.ActionCatalog.defaultSecondaryKey(BlockOp.INTERACT_ENTITY) : t;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionTarget(value); }
                        }
                );
                row.addLabel("半径", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getRangeExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setRangeExpr(e); } });
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.INTERACT_ENTITY),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.INTERACT_ENTITY) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case CHAT_ACTION:
                row.addLabel("chat", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.CHAT_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.CHAT_ACTION) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getValueExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setValueExpr(e); } });
                break;
            case SESSION_ACTION:
                row.addLabel("session", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.SESSION_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.SESSION_ACTION) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case NOTIFY_ACTION:
                row.addLabel("notify", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.NOTIFY_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.NOTIFY_ACTION) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getValueExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setValueExpr(e); } });
                break;
            case PLAY_SOUND:
                row.addLabel("play sound", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.PLAY_SOUND),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.PLAY_SOUND) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                row.addLabel("音量", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getVolumeExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setVolumeExpr(e); } });
                row.addLabel("音调", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getPitchExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setPitchExpr(e); } });
                break;
            case CLIENT_ACTION:
                row.addLabel("client", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.CLIENT_ACTION),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.CLIENT_ACTION) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case BARITONE_GOTO:
                row.addLabel("baritone goto", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.BARITONE_GOTO),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.BARITONE_GOTO) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getTargetPosExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setTargetPosExpr(e); } });
                break;
            case BARITONE_MINE: {
                final List<EditorExpr> mineTargets = block.getArgs();
                if (mineTargets.isEmpty()) {
                    EditorExpr first = block.getItemIdExpr() != null
                            ? block.getItemIdExpr()
                            : EditorExpr.string("minecraft:diamond_ore");
                    mineTargets.add(first);
                    block.setItemIdExpr(first);
                }
                row.addLabel("baritone mine", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.BARITONE_MINE),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.BARITONE_MINE) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                for (int idx = 0; idx < mineTargets.size(); idx++) {
                    final int targetIdx = idx;
                    row.addExprChip(ParamSlot.SlotShape.CAPSULE, GameIdCategory.BLOCK,
                            new ParamSlot.ExprGetter() {
                                @Override public EditorExpr get() {
                                    return targetIdx < mineTargets.size() ? mineTargets.get(targetIdx) : null;
                                }
                            },
                            new ParamSlot.ExprSetter() {
                                @Override public void set(EditorExpr e) {
                                    if (targetIdx < mineTargets.size()) {
                                        mineTargets.set(targetIdx, e);
                                        if (targetIdx == 0) {
                                            block.setItemIdExpr(e);
                                        }
                                    }
                                }
                            });
                }
                if (mineTargets.size() > 1) {
                    row.addCompactActionChip("-", new ParamSlot.ActionCallback() {
                        @Override public void run() {
                            if (mineTargets.size() > 1) {
                                mineTargets.remove(mineTargets.size() - 1);
                                block.setItemIdExpr(mineTargets.get(0));
                            }
                        }
                    });
                }
                row.addCompactActionChip("+", new ParamSlot.ActionCallback() {
                    @Override public void run() {
                        mineTargets.add(EditorExpr.string(""));
                    }
                });
                row.addLabel("数量", textColor);
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getCountExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setCountExpr(e); } });
                break;
            }
            case BARITONE_TASK:
                row.addLabel("baritone task", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.BARITONE_TASK),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.BARITONE_TASK) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                break;
            case BARITONE_FOLLOW:
                row.addLabel("baritone follow", textColor);
                row.addDropdownChip(
                        com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(BlockOp.BARITONE_FOLLOW),
                        new ParamSlot.StringGetter() {
                            @Override public String get() {
                                String m = block.getActionMode();
                                return m == null ? com.macroblocks.core.ir.ActionCatalog.defaultPrimaryKey(BlockOp.BARITONE_FOLLOW) : m;
                            }
                        },
                        new ParamSlot.StringSetter() {
                            @Override public void set(String value) { block.setActionMode(value); }
                        }
                );
                row.addExprChip(ParamSlot.SlotShape.CAPSULE,
                        "ENTITY".equals(block.getActionMode()) ? GameIdCategory.ENTITY : GameIdCategory.NONE,
                        new ParamSlot.ExprGetter() { @Override public EditorExpr get() { return block.getValueExpr(); } },
                        new ParamSlot.ExprSetter() { @Override public void set(EditorExpr e) { block.setValueExpr(e); } });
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
                        GameIdCategory.ITEM,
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
            case CALL_CUSTOM: {
                CustomBlockDef def = customDefLookup.get(block.getCustomBlockName());
                if (def != null && !def.getSignatureParts().isEmpty()) {
                    int paramIdx = 0;
                    for (CustomBlockPart part : def.getSignatureParts()) {
                        if (part.getKind() == CustomBlockPart.Kind.PARAM) {
                            final int argIndex = paramIdx++;
                            while (block.getArgs().size() <= argIndex) {
                                block.getArgs().add(EditorExpr.number(0));
                            }
                            row.addAnyExprChip(
                                    ParamSlot.SlotShape.CAPSULE,
                                    new ParamSlot.ExprGetter() {
                                        @Override public EditorExpr get() {
                                            return argIndex < block.getArgs().size() ? block.getArgs().get(argIndex) : null;
                                        }
                                    },
                                    new ParamSlot.ExprSetter() {
                                        @Override public void set(EditorExpr expr) {
                                            while (block.getArgs().size() <= argIndex) {
                                                block.getArgs().add(null);
                                            }
                                            block.getArgs().set(argIndex, expr);
                                        }
                                    }
                            );
                        } else {
                            row.addLabel(part.getText(), textColor);
                        }
                    }
                } else {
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
                }
                break;
            }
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
            case DISPLAY:
                row.addLabel("display", textColor);
                row.addAnyExprChip(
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
                        GameIdCategory.ITEM,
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
