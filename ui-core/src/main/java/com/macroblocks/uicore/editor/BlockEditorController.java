package com.macroblocks.uicore.editor;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockParam;
import com.macroblocks.core.ir.CustomBlockPart;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.InfoCatalog;
import com.macroblocks.core.ir.IrSerializer;
import com.macroblocks.core.ir.ScriptIr;
import com.macroblocks.core.ir.VariableDef;
import com.macroblocks.core.validation.PreflightReport;
import com.macroblocks.core.validation.ValidationIssue;
import com.macroblocks.core.value.MacroValue;
import com.macroblocks.core.value.ValueType;
import com.macroblocks.uicore.canvas.BlockLayoutEngine;
import com.macroblocks.uicore.canvas.CanvasViewport;
import com.macroblocks.uicore.canvas.ParamSlot;
import com.macroblocks.uicore.canvas.Rect;
import com.macroblocks.uicore.canvas.SnapTarget;
import com.macroblocks.uicore.input.UiKeyCodes;
import com.macroblocks.uicore.model.EditorBlock;
import com.macroblocks.uicore.model.EditorCustomDef;
import com.macroblocks.uicore.model.EditorDocument;
import com.macroblocks.uicore.model.EditorExpr;
import com.macroblocks.uicore.model.EditorThread;
import com.macroblocks.uicore.model.FloatingExpr;
import com.macroblocks.uicore.model.FloatingStack;
import com.macroblocks.uicore.model.UndoRedoStack;
import com.macroblocks.uicore.render.BlockShapeRenderer;
import com.macroblocks.uicore.render.IRenderContext;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Vizzy-inspired, Minecraft-mineral themed self-drawn visual block editor controller
 * operating strictly through IRenderContext.
 * Layout: Left Icon Rail (30px) + Collapsible WYSIWYG Drawer (196px) + Full-Height Infinite Canvas.
 */
public final class BlockEditorController {
    public static final int RAIL_WIDTH = 30;
    public static final int DRAWER_WIDTH = 224;
    private static final int DRAWER_HEADER_HEIGHT = 26;
    private static final int DRAWER_ADD_FOOTER_HEIGHT = 28;
    private static final int PALETTE_ITEM_GAP = 6;
    private static final int PALETTE_SCROLL_STEP = 28;
    private static final double SNAP_ENTER_RADIUS = 18.0;
    private static final double SNAP_EXIT_RADIUS = 24.0;
    private static final long SNAP_HOVER_COOLDOWN_MS = 100L;
    private static final long STATUS_AUTO_HIDE_MS = 3000L;

    public enum RailTab {
        MENU("MENU", "主菜单与文件", null),
        SEARCH("SEARCH", "搜索指令", null),
        FLOW("FLOW", "流程", ToolboxPalette.Category.FLOW),
        OPERATORS("OPERATORS", "运算", ToolboxPalette.Category.OPERATORS),
        INFORMATION("INFORMATION", "信息", ToolboxPalette.Category.INFORMATION),
        ACTIONS("ACTIONS", "动作", ToolboxPalette.Category.ACTIONS),
        VARIABLES("VARIABLES", "变量", ToolboxPalette.Category.VARIABLES),
        LISTS("LISTS", "列表", ToolboxPalette.Category.LISTS),
        CUSTOM("CUSTOM", "自定义", ToolboxPalette.Category.CUSTOM);

        public final String title;
        public final String zhTooltip;
        public final ToolboxPalette.Category paletteCategory;

        RailTab(String title, String zhTooltip, ToolboxPalette.Category paletteCategory) {
            this.title = title;
            this.zhTooltip = zhTooltip;
            this.paletteCategory = paletteCategory;
        }
    }

    private enum DragKind {
        NONE,
        PAN_CANVAS,
        THREAD_HAT,
        CUSTOM_DEF_HAT,
        CANVAS_BLOCK,
        CANVAS_EXPR,
        SLOT_EXPR,
        PALETTE_THREAD,
        PALETTE_BLOCK,
        PALETTE_EXPR,
        MARQUEE_SELECT,
        MULTI_GROUP
    }

    public enum CustomWizardMode {
        NONE,
        ENTER_NAME,
        BUILDER,
        ADD_TEXT,
        ADD_PARAM
    }

    private static final class GroupThreadItem {
        final EditorThread thread;
        final double originX;
        final double originY;

        GroupThreadItem(EditorThread thread, double originX, double originY) {
            this.thread = thread;
            this.originX = originX;
            this.originY = originY;
        }
    }

    private static final class GroupStackItem {
        final FloatingStack stack;
        final double originX;
        final double originY;

        GroupStackItem(FloatingStack stack, double originX, double originY) {
            this.stack = stack;
            this.originX = originX;
            this.originY = originY;
        }
    }

    private static final class GroupExprItem {
        final FloatingExpr floatingExpr;
        final double originX;
        final double originY;

        GroupExprItem(FloatingExpr floatingExpr, double originX, double originY) {
            this.floatingExpr = floatingExpr;
            this.originX = originX;
            this.originY = originY;
        }
    }

    private static final class RailButton {
        final String id;
        final RailTab tab;
        final Rect bounds;
        final String tooltipTitle;
        final String tooltipDesc;

        RailButton(String id, RailTab tab, Rect bounds, String tooltipTitle, String tooltipDesc) {
            this.id = id;
            this.tab = tab;
            this.bounds = bounds;
            this.tooltipTitle = tooltipTitle;
            this.tooltipDesc = tooltipDesc;
        }
    }

    private static final class DrawerButton {
        final String id;
        final String label;
        final Rect bounds;
        final int bgColor;
        final boolean centered;

        DrawerButton(String id, String label, Rect bounds, int bgColor, boolean centered) {
            this.id = id;
            this.label = label;
            this.bounds = bounds;
            this.bgColor = bgColor;
            this.centered = centered;
        }
    }

    private static final class PaletteButton {
        final ToolboxPalette.PaletteEntry entry;
        final Rect bounds;
        final BlockLayoutEngine.ThreadLayout previewThread;
        final List<BlockLayoutEngine.BlockLayout> previewBlocks;
        final BlockLayoutEngine.ExprLayout previewExpr;
        final int previewNaturalWidth;
        final float previewScale;

        PaletteButton(
                ToolboxPalette.PaletteEntry entry,
                Rect bounds,
                BlockLayoutEngine.ThreadLayout previewThread,
                List<BlockLayoutEngine.BlockLayout> previewBlocks,
                BlockLayoutEngine.ExprLayout previewExpr,
                int previewNaturalWidth,
                float previewScale
        ) {
            this.entry = entry;
            this.bounds = bounds;
            this.previewThread = previewThread;
            this.previewBlocks = previewBlocks;
            this.previewExpr = previewExpr;
            this.previewNaturalWidth = previewNaturalWidth;
            this.previewScale = previewScale;
        }
    }

    private static final class VarManageButton {
        final String varName;
        final boolean isList;
        final Rect bounds;

        VarManageButton(String varName, boolean isList, Rect bounds) {
            this.varName = varName;
            this.isList = isList;
            this.bounds = bounds;
        }
    }

    private static final class IssueBadge {
        final EditorBlock block;
        final ValidationIssue issue;
        final Rect worldBounds;

        IssueBadge(EditorBlock block, ValidationIssue issue, Rect worldBounds) {
            this.block = block;
            this.issue = issue;
            this.worldBounds = worldBounds;
        }
    }

    private final IEditorHost host;
    private final CanvasViewport viewport = new CanvasViewport();
    private final BlockLayoutEngine layoutEngine = new BlockLayoutEngine();
    private final ToolboxPalette palette = new ToolboxPalette();
    private final UndoRedoStack undoRedo = new UndoRedoStack();
    private final InlineTextEditor inlineEditor = new InlineTextEditor();

    private EditorDocument document;
    private String currentFileName;
    private BlockLayoutEngine.LayoutSnapshot lastLayout;
    private PreflightReport lastValidationReport = PreflightReport.empty();

    private int screenWidth = 800;
    private int screenHeight = 500;

    // Rail + Collapsible Drawer state
    private RailTab activeRailTab = RailTab.FLOW;
    private boolean drawerOpen = true;
    private boolean showGrid = true;
    private boolean loadListOpen = false;
    private int menuScrollOffset = 0;

    // Tactile pressed visual feedback
    private String pressedControlId;
    private ParamSlot pressedSlot;

    // Inline variable / list creation state inside drawer
    private boolean creatingVarActive = false;
    private boolean creatingVarIsList = false;
    private Rect creatingVarChipRect = new Rect(0, 0, 0, 0);
    private Rect addVariableButtonRect = new Rect(0, 0, 0, 0);
    private int totalPaletteContentHeight = 0;

    // Hitboxes rebuilt on layout
    private final List<RailButton> railButtons = new ArrayList<RailButton>();
    private Rect drawerCloseRect = new Rect(0, 0, 0, 0);
    private Rect scriptNameRect = new Rect(0, 0, 0, 0);
    private final List<DrawerButton> menuButtons = new ArrayList<DrawerButton>();
    private final List<String> loadScriptNames = new ArrayList<String>();
    private final List<Rect> loadScriptRects = new ArrayList<Rect>();
    private Rect gridToggleRect = new Rect(0, 0, 0, 0);
    private final List<PaletteButton> paletteButtons = new ArrayList<PaletteButton>();
    private final List<VarManageButton> varManageButtons = new ArrayList<VarManageButton>();
    private final List<IssueBadge> issueBadges = new ArrayList<IssueBadge>();

    // Floating zoom pill hitboxes
    private Rect zoomOutRect = new Rect(0, 0, 0, 0);
    private Rect zoomLabelRect = new Rect(0, 0, 0, 0);
    private Rect zoomInRect = new Rect(0, 0, 0, 0);
    private Rect zoomFitRect = new Rect(0, 0, 0, 0);

    // Selection state (single legacy fields kept synced when exactly 1 item is selected)
    private EditorThread selectedThread;
    private EditorBlock selectedBlock;
    private List<EditorBlock> selectedParentList;
    private int selectedIndexInParent = -1;
    private FloatingExpr selectedFloatingExpr;

    // Multi-selection state (identity-matched lists)
    private final List<EditorThread> selectedThreads = new ArrayList<EditorThread>();
    private final List<EditorBlock> selectedBlocks = new ArrayList<EditorBlock>();
    private final List<FloatingExpr> selectedFloatingExprs = new ArrayList<FloatingExpr>();

    // Right-drag marquee box-select state
    private boolean marqueeAdditive;
    private double marqueeCurX;
    private double marqueeCurY;
    private final List<EditorThread> marqueeBaseThreads = new ArrayList<EditorThread>();
    private final List<EditorBlock> marqueeBaseBlocks = new ArrayList<EditorBlock>();
    private final List<FloatingExpr> marqueeBaseExprs = new ArrayList<FloatingExpr>();

    // Multi-group drag state
    private final List<GroupThreadItem> groupDragThreads = new ArrayList<GroupThreadItem>();
    private final List<GroupStackItem> groupDragStacks = new ArrayList<GroupStackItem>();
    private final List<GroupExprItem> groupDragExprs = new ArrayList<GroupExprItem>();
    private EditorThread pendingCollapseThread;
    private EditorBlock pendingCollapseBlock;
    private BlockLayoutEngine.BlockLayout pendingCollapseBlockLayout;
    private FloatingExpr pendingCollapseExpr;
    private boolean ctrlHeld;

    // Floating action buttons, variable management dialog & inline shape
    private Rect dupSingleButtonRect = new Rect(0, 0, 0, 0);
    private Rect dupStackButtonRect = new Rect(0, 0, 0, 0);
    private String activeVarDialogName;
    private boolean activeVarDialogIsList;
    private Rect varDialogRect = new Rect(0, 0, 0, 0);
    private Rect varDialogRenameRect = new Rect(0, 0, 0, 0);
    private Rect varDialogDeleteRect = new Rect(0, 0, 0, 0);
    private Rect varDialogCancelRect = new Rect(0, 0, 0, 0);
    private ParamSlot.SlotShape inlineEditShape = ParamSlot.SlotShape.RECT;
    private boolean liveEditCanvasActive = false;
    private EditorExpr liveEditTargetExpr;
    private EditorThread liveEditTargetThread;
    private EditorBlock liveEditTargetBlock;
    private EditorCustomDef liveEditTargetCustomDef;
    private EditorExpr liveEditTargetParentExpr;
    private int liveEditTargetSlotIndex = -1;

    // Hover tooltip state
    private ToolboxPalette.PaletteEntry hoveredPaletteEntry;
    private String hoveredTooltipTitle;
    private String hoveredTooltipDescription;
    private int hoveredAnchorY;

    // Quick-replace popup state
    private ValidationIssue activeQuickFixIssue;
    private EditorBlock activeQuickFixBlock;
    private Rect quickFixPopupRect = new Rect(0, 0, 0, 0);
    private final List<Rect> quickFixSuggestionRects = new ArrayList<Rect>();
    private Rect quickFixReplaceAllRect = new Rect(0, 0, 0, 0);

    // Dropdown popup state (BLOCK_DESIGN_SPEC.md section 5)
    private static final int DROPDOWN_ROW_HEIGHT = 16;
    private static final int DROPDOWN_MAX_VISIBLE_ROWS = 6;
    private static final int DROPDOWN_SCROLLBAR_WIDTH = 6;
    private EditorThread activeDropdownThread;
    private EditorBlock activeDropdownBlock;
    private EditorExpr activeDropdownExpr;
    private int activeDropdownSlotIndex = -1;
    private List<InfoCatalog.Option> activeDropdownOptions = Collections.emptyList();
    private int activeDropdownScroll = 0;
    private int activeDropdownHighlight = -1;
    private boolean activeDropdownDraggingThumb = false;
    private int activeDropdownThumbDragOffsetY = 0;
    private Rect dropdownTriggerScreenRect = new Rect(0, 0, 0, 0);
    private Rect dropdownMenuRect = new Rect(0, 0, 0, 0);
    private Rect dropdownScrollbarTrackRect = new Rect(0, 0, 0, 0);
    private Rect dropdownScrollbarThumbRect = new Rect(0, 0, 0, 0);
    private boolean dropdownFlippedUp = false;
    private float activeDropdownScale = 1.0f;
    private int dropdownLogicalW = 0;
    private int dropdownLogicalH = 0;
    private int lastRenderMouseX = -1000;
    private int lastRenderMouseY = -1000;
    private boolean quickFixReplaceAll = false;

    // Key capture state (raw key chord recording & physical key detection)
    private EditorThread activeKeyCaptureThread;
    private EditorBlock activeKeyCaptureBlock;
    private EditorExpr activeKeyCaptureExpr;
    private int activeKeyCaptureSlotIndex = -1;
    private final Set<String> keyCaptureHeldTokens = new LinkedHashSet<String>();
    private final Set<String> keyCaptureChordTokens = new LinkedHashSet<String>();
    private Rect activeKeyCaptureScreenRect = new Rect(0, 0, 0, 0);

    // Exit confirmation dialog state
    private String cleanDocumentSnapshot = "";
    private boolean exitConfirmDialogOpen = false;
    private Rect exitDialogRect = new Rect(0, 0, 0, 0);
    private Rect exitDialogSaveRect = new Rect(0, 0, 0, 0);

    // Search drawer state (left rail 🔍 / Ctrl+F)
    private String searchQuery = "";
    private boolean searchInputFocused = false;
    private RailTab lastNonSearchTab = RailTab.FLOW;
    private Rect searchInputRect = new Rect(0, 0, 0, 0);
    private Rect searchClearRect = new Rect(0, 0, 0, 0);
    private List<ToolboxPalette.PaletteEntry> cachedSearchEntries = Collections.emptyList();
    private CommandAssistResult activeCommandAssist = CommandAssistResult.EMPTY;
    private Rect exitDialogDiscardRect = new Rect(0, 0, 0, 0);
    private Rect exitDialogCancelRect = new Rect(0, 0, 0, 0);

    // Custom instruction creation wizard & purple definition hat state (函数封装.mp4)
    private EditorCustomDef selectedCustomDef;
    private EditorCustomDef draggedCustomDef;
    private double customDefOriginX;
    private double customDefOriginY;
    private Rect createCustomButtonRect = new Rect(0, 0, 0, 0);
    private CustomWizardMode customWizardMode = CustomWizardMode.NONE;
    private String customWizardName = "";
    private final List<CustomBlockPart> customWizardParts = new ArrayList<CustomBlockPart>();
    private String customWizardInput = "";
    private String customWizardError = "";
    private Rect wizDialogRect = new Rect(0, 0, 0, 0);
    private Rect wizBtnCancelRect = new Rect(0, 0, 0, 0);
    private Rect wizBtnConfirmRect = new Rect(0, 0, 0, 0);
    private Rect wizBtnAddTextRect = new Rect(0, 0, 0, 0);
    private Rect wizBtnAddParamRect = new Rect(0, 0, 0, 0);
    private Rect wizBtnUndoPartRect = new Rect(0, 0, 0, 0);
    private Rect wizInputBoxRect = new Rect(0, 0, 0, 0);
    private Rect wizPreviewRect = new Rect(0, 0, 0, 0);

    // Custom instruction deletion confirmation modal state
    private EditorCustomDef pendingDeleteCustomDef;
    private int pendingDeleteCustomDefUsages;
    private boolean pendingDeleteCustomDefSnapshotPushed;
    private Rect customDeleteDialogRect = new Rect(0, 0, 0, 0);
    private Rect customDeleteConfirmRect = new Rect(0, 0, 0, 0);
    private Rect customDeleteCancelRect = new Rect(0, 0, 0, 0);

    // Game ID Chinese autocomplete popup state
    private static final int SUGGEST_MAX_RESULTS = 30;
    private GameIdCategory activeSuggestCategory = GameIdCategory.NONE;
    private List<GameIdSuggestion> activeSuggestions = Collections.emptyList();
    private int activeSuggestScroll = 0;
    private int activeSuggestHighlight = 0;
    private boolean suggestUserNavigated = false;
    private boolean suggestDraggingThumb = false;
    private int suggestThumbDragOffsetY = 0;
    private Rect suggestMenuRect = new Rect(0, 0, 0, 0);
    private Rect suggestScrollbarTrackRect = new Rect(0, 0, 0, 0);
    private Rect suggestScrollbarThumbRect = new Rect(0, 0, 0, 0);
    private float activeSuggestScale = 1.0f;
    private int suggestLogicalW = 0;
    private int suggestLogicalH = 0;

    // Drag state
    private DragKind dragKind = DragKind.NONE;
    private boolean dragActivated;
    private double dragStartX;
    private double dragStartY;
    private EditorThread draggedThread;
    private double threadOriginX;
    private double threadOriginY;
    private EditorBlock draggedBlock;
    private final List<EditorBlock> draggedBlockChain = new ArrayList<EditorBlock>();
    private List<EditorBlock> blockOriginList;
    private int blockOriginIndex = -1;
    private EditorExpr draggedExpr;
    private FloatingExpr draggedFloatingExpr;
    private ParamSlot pendingExprSlot;
    private boolean drawerAutoCollapsedByDrag;
    private boolean altHeld;
    private double dragGrabOffsetX;
    private double dragGrabOffsetY;
    private String dragPreviewLabel;
    private int dragPreviewColor;
    private SnapTarget activeSnapTarget;
    private SnapTarget visualSnapTarget;
    private SnapTarget lastHoveredSnapTarget;
    private final List<SnapTarget> dragBaseStatementSnaps = new ArrayList<SnapTarget>();
    private IRenderContext lastRenderContext;
    private long lastSnapHoverSoundMs = 0L;
    private boolean rejectedElseChainNearInvalidPrev;
    private FloatingStack hoveredHatAttachStack;

    private String statusText = "";
    private int statusColor = 0xFF94A3B8;
    private long statusSetTimeMs = 0L;
    private double lastClickScreenX = 0.0;
    private long lastInlineClickTimeMs = 0L;

    public BlockEditorController(IEditorHost host) {
        this.host = host;
        loadInitialDocument();
        syncPaletteWithDocument();
        revalidateDocument();
    }

    private void loadInitialDocument() {
        String active = host != null ? host.getActiveScriptFile() : null;
        if (active != null && host != null) {
            try {
                ScriptIr ir = host.loadScript(active);
                this.document = EditorDocument.fromScriptIr(ir);
                this.currentFileName = active;
                markDocumentClean();
                setStatus("已加载 " + active, 0xFF4ADE80);
                return;
            } catch (Exception e) {
                setStatus("加载失败: " + e.getMessage(), 0xFFF87171);
            }
        }
        String mcVer = host != null ? host.getMinecraftVersion() : "1.21.10";
        this.document = EditorDocument.createBlank("my_macro", mcVer);
        this.currentFileName = "my_macro.json";
        markDocumentClean();
    }

    public void loadDocumentFromIr(ScriptIr ir, String fileName) {
        cancelInlineAndVarCreation();
        undoRedo.clear();
        clearSelection();
        closeQuickFix();
        this.document = EditorDocument.fromScriptIr(ir);
        this.currentFileName = fileName;
        this.loadListOpen = false;
        clearCustomDeleteConfirm();
        viewport.reset();
        syncPaletteWithDocument();
        revalidateDocument();
        markDocumentClean();
        setStatus("已加载 " + (fileName != null ? fileName : ir.getScriptName()), 0xFF4ADE80);
    }

    private void syncPaletteWithDocument() {
        palette.syncDocumentVariables(document != null ? document.getVariables() : Collections.<VariableDef>emptyList());
        refreshCustomPalette();
    }

    private void cancelInlineAndVarCreation() {
        if (creatingVarActive && !inlineEditor.isActive()) {
            creatingVarActive = false;
        }
        if (!inlineEditor.isActive() && liveEditCanvasActive) {
            clearLiveEditTarget();
        }
        lastInlineClickTimeMs = 0L;
        inlineEditor.cancel();
        clearSuggestPopup();
        clearLiveEditTarget();
        creatingVarActive = false;
        activeVarDialogName = null;
        cancelKeyCapture();
    }

    private void clearLiveEditTarget() {
        liveEditCanvasActive = false;
        liveEditTargetExpr = null;
        liveEditTargetThread = null;
        liveEditTargetBlock = null;
        liveEditTargetCustomDef = null;
        liveEditTargetParentExpr = null;
        liveEditTargetSlotIndex = -1;
    }

    private void setLiveEditExpr(EditorExpr expr) {
        clearLiveEditTarget();
        if (expr != null) {
            liveEditCanvasActive = true;
            liveEditTargetExpr = expr;
        }
    }

    private void setLiveEditSlot(ParamSlot slot) {
        clearLiveEditTarget();
        if (slot != null) {
            liveEditCanvasActive = true;
            liveEditTargetThread = slot.getOwnerThread();
            liveEditTargetBlock = slot.getOwnerBlock();
            liveEditTargetCustomDef = slot.getOwnerCustomDef();
            liveEditTargetParentExpr = slot.getParentExpr();
            liveEditTargetSlotIndex = slot.getSlotIndexInOwner();
        }
    }

    private BlockLayoutEngine.LiveEditOverlay buildLiveEditOverlay() {
        if (!inlineEditor.isActive() || !liveEditCanvasActive) {
            return null;
        }
        return new BlockLayoutEngine.LiveEditOverlay(
                liveEditTargetExpr,
                liveEditTargetThread,
                liveEditTargetBlock,
                liveEditTargetCustomDef,
                liveEditTargetParentExpr,
                liveEditTargetSlotIndex,
                inlineEditor.getText(),
                inlineEditor.getCursor(),
                inlineEditor.isSelectAllPending(),
                inlineEditor.isInvalidInput()
        );
    }

    private BlockLayoutEngine.DragInsertPreview buildDragInsertPreview(IRenderContext rc) {
        if (!dragActivated
                || activeSnapTarget == null
                || activeSnapTarget.getKind() != SnapTarget.Kind.STATEMENT_INSERT
                || draggedBlockChain.isEmpty()) {
            return null;
        }
        int gapH = BlockLayoutEngine.BLOCK_ROW_HEIGHT;
        List<BlockLayoutEngine.BlockLayout> chainLayouts = layoutEngine.layoutDragBlockChain(draggedBlockChain, rc);
        if (!chainLayouts.isEmpty()) {
            BlockLayoutEngine.BlockLayout first = chainLayouts.get(0);
            BlockLayoutEngine.BlockLayout last = chainLayouts.get(chainLayouts.size() - 1);
            gapH = Math.max(BlockLayoutEngine.BLOCK_ROW_HEIGHT, last.totalBounds.bottom() - first.totalBounds.y);
        }
        return new BlockLayoutEngine.DragInsertPreview(
                activeSnapTarget.getTargetList(),
                activeSnapTarget.getInsertIndex(),
                gapH
        );
    }

    public int getCanvasLeft() {
        return RAIL_WIDTH + (drawerOpen ? DRAWER_WIDTH : 0);
    }

    public void updateLayout(IRenderContext rc, int width, int height) {
        if (creatingVarActive && !inlineEditor.isActive()) {
            creatingVarActive = false;
        }
        if (!inlineEditor.isActive() && liveEditCanvasActive) {
            clearLiveEditTarget();
        }
        this.lastRenderContext = rc;
        this.screenWidth = Math.max(420, width);
        this.screenHeight = Math.max(250, height);
        BlockLayoutEngine.LiveEditOverlay liveEdit = buildLiveEditOverlay();
        BlockLayoutEngine.DragInsertPreview insertPreview = buildDragInsertPreview(rc);
        layoutEngine.setCustomDefLookup(buildCustomDefLookup());
        layoutEngine.setActiveKeyCapture(
                activeKeyCaptureThread,
                activeKeyCaptureBlock,
                activeKeyCaptureExpr,
                activeKeyCaptureSlotIndex,
                UiKeyCodes.normalizeCombo(keyCaptureChordTokens)
        );
        this.lastLayout = layoutEngine.compute(document, rc, liveEdit, insertPreview);
        if (liveEdit != null && this.lastLayout.liveEditBounds != null) {
            inlineEditor.setScreenBounds(worldToScreenRect(this.lastLayout.liveEditBounds));
        }
        visualSnapTarget = null;
        if (insertPreview != null) {
            for (SnapTarget st : this.lastLayout.statementSnapTargets) {
                if (st.getTargetList() == insertPreview.targetList
                        && st.getInsertIndex() == insertPreview.insertIndex) {
                    visualSnapTarget = st;
                    break;
                }
            }
        }
        rebuildIssueBadges(rc);
        rebuildChromeHitboxes(rc);
        rebuildQuickFixLayout(rc);
        rebuildVarDialogLayout(rc);
        rebuildExitDialogLayout();
        rebuildCustomDeleteDialogLayout();
    }

    public void render(IRenderContext rc, int width, int height, int mouseX, int mouseY) {
        this.lastRenderMouseX = mouseX;
        this.lastRenderMouseY = mouseY;
        updateLayout(rc, width, height);
        updateHoverState(mouseX, mouseY);

        // 1. Full-height Infinite Canvas
        renderCanvas(rc, mouseX, mouseY);

        // 2. Collapsible Drawer (when open)
        if (drawerOpen) {
            renderDrawer(rc, mouseX, mouseY);
        }

        // 3. Far-left Icon Rail
        renderIconRail(rc, mouseX, mouseY);

        // 4. Quick-Replace & Variable management overlays
        if (activeQuickFixIssue != null) {
            renderQuickFixPopup(rc, mouseX, mouseY);
        }
        if (activeVarDialogName != null) {
            renderVarManageDialog(rc, mouseX, mouseY);
        }

        // 5. Inline text editor overlay & Game ID / Command autocomplete popup
        if (inlineEditor.isActive()) {
            renderInlineEditor(rc);
            if (isSuggestPopupOpen()) {
                renderActiveSuggestPopup(rc, mouseX, mouseY);
            }
            if (activeSuggestCategory == GameIdCategory.COMMAND) {
                renderCommandAssistBar(rc);
            }
        }

        // 6. Chinese hover tooltip card (when not actively dragging and no dropdown/modal open)
        if (!dragActivated && !isDropdownOpen() && !isSuggestPopupOpen() && !exitConfirmDialogOpen
                && !isCustomWizardOpen() && !isCustomDeleteConfirmOpen()
                && hoveredTooltipTitle != null && !hoveredTooltipTitle.isEmpty()) {
            renderTooltipCard(rc);
        }

        // 6b. Active screen-space dropdown popup overlay (1.0x crisp scale)
        if (isDropdownOpen()) {
            ParamSlot activeSlot = findActiveDropdownSlot();
            if (activeSlot == null) {
                closeDropdown();
            } else {
                renderActiveDropdownMenu(rc, activeSlot, mouseX, mouseY);
            }
        }

        // 6c. Exit confirmation modal dialog (above everything except active drag ghost)
        if (exitConfirmDialogOpen) {
            renderExitConfirmDialog(rc, mouseX, mouseY);
        }

        // 6d. Custom instruction creation wizard modal
        if (isCustomWizardOpen()) {
            renderCustomWizardDialog(rc, mouseX, mouseY);
        }

        // 6e. Custom instruction cascade-delete confirmation modal
        if (isCustomDeleteConfirmOpen()) {
            renderCustomDeleteConfirmDialog(rc, mouseX, mouseY);
        }

        // 7. Drag ghost overlay (highest z-order: above left rail & delete overlay)
        if (dragActivated && dragKind != DragKind.PAN_CANVAS) {
            renderDragGhost(rc, mouseX, mouseY);
        }
    }

    private void updateHoverState(int mouseX, int mouseY) {
        hoveredPaletteEntry = null;
        hoveredTooltipTitle = null;
        hoveredTooltipDescription = null;

        if (dragActivated || activeQuickFixIssue != null || activeVarDialogName != null || inlineEditor.isActive()
                || exitConfirmDialogOpen || isCustomDeleteConfirmOpen()) {
            return;
        }

        for (RailButton rb : railButtons) {
            if (rb.bounds.contains(mouseX, mouseY)) {
                hoveredTooltipTitle = rb.tooltipTitle;
                hoveredTooltipDescription = rb.tooltipDesc;
                hoveredAnchorY = rb.bounds.y;
                return;
            }
        }

        if (dupSingleButtonRect.w > 0 && dupSingleButtonRect.contains(mouseX, mouseY)) {
            hoveredTooltipTitle = selectedFloatingExpr != null ? "复制表达式" : "复制单个指令";
            hoveredTooltipDescription = "在下方创建一份完整副本 (快捷键 Ctrl+D)；按 Delete 可删除选中项。";
            hoveredAnchorY = dupSingleButtonRect.y;
            return;
        }
        if (dupStackButtonRect.w > 0 && dupStackButtonRect.contains(mouseX, mouseY)) {
            hoveredTooltipTitle = "复制整段指令";
            hoveredTooltipDescription = "将当前选中指令及其下方整段连续指令一起复制到栈尾。";
            hoveredAnchorY = dupStackButtonRect.y;
            return;
        }

        if (drawerOpen && activeRailTab != RailTab.MENU && mouseX >= RAIL_WIDTH && mouseX < getCanvasLeft()) {
            int listTop = DRAWER_HEADER_HEIGHT + 4;
            int listBottom = getPaletteListBottom();
            if (mouseY >= listTop && mouseY < listBottom) {
                for (VarManageButton vmb : varManageButtons) {
                    if (vmb.bounds.contains(mouseX, mouseY)) {
                        hoveredTooltipTitle = vmb.isList ? "管理列表: " + vmb.varName : "管理变量: " + vmb.varName;
                        hoveredTooltipDescription = "点击重命名或全局删除；也可以右键点击变量胶囊快速管理。";
                        hoveredAnchorY = vmb.bounds.y;
                        return;
                    }
                }
                for (PaletteButton pb : paletteButtons) {
                    if (pb.bounds.contains(mouseX, mouseY)) {
                        hoveredPaletteEntry = pb.entry;
                        hoveredTooltipTitle = pb.entry.getZhTitle();
                        hoveredTooltipDescription = isPaletteEntryLocked(pb.entry)
                                ? pb.entry.getZhDescription() + "（未检测到 Baritone 模组，安装后自动解锁）"
                                : pb.entry.getZhDescription();
                        hoveredAnchorY = pb.bounds.y;
                        return;
                    }
                }
            }
        }
    }

    private int getPaletteListBottom() {
        if (isVarOrListTab() || activeRailTab == RailTab.CUSTOM) {
            return Math.max(DRAWER_HEADER_HEIGHT + 20, screenHeight - DRAWER_ADD_FOOTER_HEIGHT);
        }
        return screenHeight - 4;
    }

    private boolean isVarOrListTab() {
        return activeRailTab == RailTab.VARIABLES || activeRailTab == RailTab.LISTS;
    }

    private void renderCanvas(IRenderContext rc, int mouseX, int mouseY) {
        int canvasX = getCanvasLeft();
        int canvasY = 0;
        int canvasW = Math.max(1, screenWidth - canvasX);
        int canvasH = Math.max(1, screenHeight);

        rc.fillRect(canvasX, canvasY, canvasW, canvasH, 0xFF23272E);

        rc.enableScissor(canvasX, canvasY, canvasW, canvasH);
        if (showGrid) {
            renderCanvasGrid(rc, canvasX, canvasY, canvasW, canvasH);
        }

        rc.pushMatrix();
        rc.translate((float) (canvasX + viewport.getPanX()), (float) (canvasY + viewport.getPanY()));
        rc.scale(viewport.getZoom(), viewport.getZoom());

        if (lastLayout != null) {
            // Render priority: 1. Unselected non-compiling -> 2. Compiling (unselected threads) -> 3. Selected highlighted -> (4. Dragging on top)
            for (BlockLayoutEngine.FloatingStackLayout fl : lastLayout.floatingStacks) {
                if (!isFloatingStackSelected(fl)) {
                    renderFloatingStack(rc, fl);
                }
            }
            for (BlockLayoutEngine.FloatingExprLayout fel : lastLayout.floatingExprs) {
                if (!isFloatingExprSelected(fel.floatingExpr)) {
                    renderFloatingExpr(rc, fel);
                }
            }
            for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
                if (!isThreadSelected(tl.thread) && !isDraggedThread(tl.thread)) {
                    renderThread(rc, tl);
                }
            }
            for (BlockLayoutEngine.CustomDefLayout cdl : lastLayout.customDefs) {
                if (cdl.customDef != selectedCustomDef && !isDraggedCustomDef(cdl.customDef)) {
                    renderCustomDef(rc, cdl);
                }
            }
            for (BlockLayoutEngine.FloatingStackLayout fl : lastLayout.floatingStacks) {
                if (isFloatingStackSelected(fl)) {
                    renderFloatingStack(rc, fl);
                }
            }
            for (BlockLayoutEngine.FloatingExprLayout fel : lastLayout.floatingExprs) {
                if (isFloatingExprSelected(fel.floatingExpr)) {
                    renderFloatingExpr(rc, fel);
                }
            }
            for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
                if (isThreadSelected(tl.thread) && !isDraggedThread(tl.thread)) {
                    renderThread(rc, tl);
                }
            }
            for (BlockLayoutEngine.CustomDefLayout cdl : lastLayout.customDefs) {
                if (cdl.customDef == selectedCustomDef && !isDraggedCustomDef(cdl.customDef)) {
                    renderCustomDef(rc, cdl);
                }
            }
        }

        for (IssueBadge badge : issueBadges) {
            Rect br = badge.worldBounds;
            rc.fillRect(br.x, br.y, br.w, br.h, 0xFFDC2626);
            rc.drawBorder(br.x, br.y, br.w, br.h, 0xFFFCA5A5, 1);
            int tx = br.x + (br.w - rc.measureTextWidth("!")) / 2;
            int ty = BlockShapeRenderer.centerTextY(br.y, br.h, rc);
            rc.drawText("!", tx, ty, 0xFFFFFFFF, true);
        }

        if (dragActivated && hoveredHatAttachStack != null && lastLayout != null) {
            for (BlockLayoutEngine.FloatingStackLayout fl : lastLayout.floatingStacks) {
                if (fl.stack == hoveredHatAttachStack && fl.totalBounds != null) {
                    int barW = fl.blocks.isEmpty() ? fl.totalBounds.w : Math.max(148, fl.blocks.get(0).headerBounds.w);
                    rc.fillRect(fl.totalBounds.x, fl.totalBounds.y - 2, barW, 3, 0xFF38BDF8);
                    break;
                }
            }
        }

        if (dragActivated && activeSnapTarget != null) {
            SnapTarget displayTarget = (activeSnapTarget.getKind() == SnapTarget.Kind.STATEMENT_INSERT && visualSnapTarget != null)
                    ? visualSnapTarget
                    : activeSnapTarget;
            Rect r = displayTarget.getHighlightRect();
            if (displayTarget.getKind() == SnapTarget.Kind.STATEMENT_INSERT) {
                if (r.h >= 12) {
                    BlockShapeRenderer.fillStackBlock(rc, r.x, r.y, r.w, r.h, 0x3800A8E8, true, true);
                    rc.fillRect(r.x, r.y, r.w, 2, 0xFF38BDF8);
                } else {
                    rc.fillRect(r.x, r.y + 1, r.w, 3, 0xFF00A8E8);
                }
            } else {
                BlockShapeRenderer.drawSlotOutline(
                        rc,
                        displayTarget.getTargetExprSlot().getSlotShape(),
                        r.x - 1,
                        r.y - 1,
                        r.w + 2,
                        r.h + 2,
                        0xFF4ADE80,
                        2
                );
            }
        }

        rc.popMatrix();
        rc.disableScissor();

        if (dragKind == DragKind.MARQUEE_SELECT && dragActivated) {
            int mx1 = (int) Math.round(Math.min(dragStartX, marqueeCurX));
            int my1 = (int) Math.round(Math.min(dragStartY, marqueeCurY));
            int mx2 = (int) Math.round(Math.max(dragStartX, marqueeCurX));
            int my2 = (int) Math.round(Math.max(dragStartY, marqueeCurY));
            int mw = Math.max(1, mx2 - mx1);
            int mh = Math.max(1, my2 - my1);
            rc.enableScissor(canvasX, canvasY, canvasW, canvasH);
            rc.fillRect(mx1, my1, mw, mh, 0x2800A8E8);
            rc.drawBorder(mx1, my1, mw, mh, 0xFF38BDF8, 1);
            rc.disableScissor();
        }

        renderFloatingDuplicateButtons(rc, canvasX, mouseX, mouseY);
        renderFloatingTopRightPill(rc, canvasX);
        renderFloatingZoomPill(rc, mouseX, mouseY);
    }

    private boolean isFloatingStackSelected(BlockLayoutEngine.FloatingStackLayout fl) {
        if (fl == null || selectedBlocks.isEmpty()) {
            return false;
        }
        for (BlockLayoutEngine.BlockLayout bl : fl.blocks) {
            if (isBlockSelected(bl.block)) {
                return true;
            }
        }
        return false;
    }

    private boolean isDraggedThread(EditorThread thread) {
        if (!dragActivated) {
            return false;
        }
        if (dragKind == DragKind.THREAD_HAT && draggedThread == thread) {
            return true;
        }
        if (dragKind == DragKind.MULTI_GROUP) {
            for (GroupThreadItem item : groupDragThreads) {
                if (item.thread == thread) {
                    return true;
                }
            }
        }
        return false;
    }

    private void renderFloatingDuplicateButtons(IRenderContext rc, int canvasX, int mouseX, int mouseY) {
        if (dragActivated || inlineEditor.isActive() || activeQuickFixIssue != null) {
            return;
        }
        if (dupSingleButtonRect.w > 0 && dupSingleButtonRect.x >= canvasX) {
            boolean hover = dupSingleButtonRect.contains(mouseX, mouseY);
            boolean pressed = "dup_single".equals(pressedControlId);
            int bg = hover ? 0xFF3B82F6 : 0xFF2563EB;
            BlockShapeRenderer.drawTactileButton(rc, dupSingleButtonRect.x, dupSingleButtonRect.y,
                    dupSingleButtonRect.w, dupSingleButtonRect.h, "", bg, 0xFFFFFFFF, pressed, hover);
            UiIcons.drawDuplicateSingle(rc, dupSingleButtonRect.x + 1, dupSingleButtonRect.y + 1, 0xFFFFFFFF);
        }
        if (dupStackButtonRect.w > 0 && dupStackButtonRect.x >= canvasX) {
            boolean hover = dupStackButtonRect.contains(mouseX, mouseY);
            boolean pressed = "dup_stack".equals(pressedControlId);
            int bg = hover ? 0xFF3B82F6 : 0xFF1D4ED8;
            BlockShapeRenderer.drawTactileButton(rc, dupStackButtonRect.x, dupStackButtonRect.y,
                    dupStackButtonRect.w, dupStackButtonRect.h, "", bg, 0xFFFFFFFF, pressed, hover);
            UiIcons.drawDuplicateStack(rc, dupStackButtonRect.x + 1, dupStackButtonRect.y + 1, 0xFFFFFFFF);
        }
    }

    private void renderFloatingStack(IRenderContext rc, BlockLayoutEngine.FloatingStackLayout fl) {
        for (BlockLayoutEngine.BlockLayout bl : fl.blocks) {
            renderBlock(rc, bl, true);
        }
    }

    private void renderFloatingExpr(IRenderContext rc, BlockLayoutEngine.FloatingExprLayout fel) {
        if (fel.exprLayout == null) {
            return;
        }
        renderExprLayout(rc, fel.exprLayout, false, false);
        if (isFloatingExprSelected(fel.floatingExpr)) {
            Rect r = fel.exprLayout.bounds;
            BlockShapeRenderer.drawSlotOutline(rc, fel.exprLayout.shape,
                    r.x - 1, r.y - 1, r.w + 2, r.h + 2, 0xFF00D4FF, 2);
        }
    }

    private void renderCanvasGrid(IRenderContext rc, int cx, int cy, int cw, int ch) {
        double minor = 24.0 * viewport.getZoom();
        while (minor < 16.0) {
            minor *= 2.0;
        }
        while (minor > 64.0) {
            minor /= 2.0;
        }
        double major = minor * 4.0;

        double offsetX = ((viewport.getPanX() % minor) + minor) % minor;
        double offsetY = ((viewport.getPanY() % minor) + minor) % minor;
        for (double gx = cx + offsetX; gx < cx + cw; gx += minor) {
            rc.fillRect((int) gx, cy, 1, ch, 0xFF282D36);
        }
        for (double gy = cy + offsetY; gy < cy + ch; gy += minor) {
            rc.fillRect(cx, (int) gy, cw, 1, 0xFF282D36);
        }

        double majorOffsetX = ((viewport.getPanX() % major) + major) % major;
        double majorOffsetY = ((viewport.getPanY() % major) + major) % major;
        for (double gx = cx + majorOffsetX; gx < cx + cw; gx += major) {
            rc.fillRect((int) gx, cy, 1, ch, 0xFF323946);
        }
        for (double gy = cy + majorOffsetY; gy < cy + ch; gy += major) {
            rc.fillRect(cx, (int) gy, cw, 1, 0xFF323946);
        }
    }

    private void renderFloatingTopRightPill(IRenderContext rc, int canvasX) {
        if (!statusText.isEmpty() && statusSetTimeMs > 0L
                && System.currentTimeMillis() - statusSetTimeMs >= STATUS_AUTO_HIDE_MS) {
            statusText = "";
        }
        String namePart = document.getScriptName();
        String label = statusText.isEmpty() ? namePart : (namePart + "  |  " + statusText);
        int pillW = Math.min(Math.max(80, rc.measureTextWidth(label) + 16), Math.max(80, screenWidth - canvasX - 24));
        int pillH = 18;
        int px = screenWidth - pillW - 10;
        int py = 8;
        rc.fillRect(px, py, pillW, pillH, 0xB814171C);
        rc.drawBorder(px, py, pillW, pillH, 0xFF2D333B, 1);
        int ty = BlockShapeRenderer.centerTextY(py, pillH, rc);
        rc.drawText(namePart, px + 8, ty, 0xFFE2E8F0, false);
        if (!statusText.isEmpty()) {
            int sepX = px + 8 + rc.measureTextWidth(namePart + "  |  ");
            if (sepX + 20 < px + pillW) {
                rc.drawText(statusText, sepX, ty, statusColor, false);
            }
        }
    }

    private void renderFloatingZoomPill(IRenderContext rc, int mouseX, int mouseY) {
        String zoomPct = String.format(Locale.ROOT, "%.0f%%", viewport.getZoom() * 100.0f);
        drawZoomSegment(rc, "zoom_out", zoomOutRect, "-", mouseX, mouseY, 0xFFE2E8F0);
        drawZoomSegment(rc, "zoom_reset", zoomLabelRect, zoomPct, mouseX, mouseY, 0xFF94A3B8);
        drawZoomSegment(rc, "zoom_in", zoomInRect, "+", mouseX, mouseY, 0xFFE2E8F0);
        drawZoomSegment(rc, "zoom_fit", zoomFitRect, "适应", mouseX, mouseY, 0xFF38BDF8);
    }

    private void drawZoomSegment(IRenderContext rc, String id, Rect r, String text, int mouseX, int mouseY, int textColor) {
        boolean hover = r.contains(mouseX, mouseY);
        boolean pressed = id.equals(pressedControlId);
        int bg = hover ? 0xFF252B36 : 0xFF171B22;
        BlockShapeRenderer.drawTactileButton(rc, r.x, r.y, r.w, r.h, text, bg, textColor, pressed, hover);
    }

    private void renderThread(IRenderContext rc, BlockLayoutEngine.ThreadLayout tl) {
        boolean threadSelected = isThreadSelected(tl.thread);
        renderThreadHeaderOnly(rc, tl, threadSelected);
        for (BlockLayoutEngine.BlockLayout bl : tl.blocks) {
            renderBlock(rc, bl, false);
        }
    }

    private void renderCustomDef(IRenderContext rc, BlockLayoutEngine.CustomDefLayout cdl) {
        boolean selected = (cdl.customDef == selectedCustomDef);
        renderCustomDefHeaderOnly(rc, cdl, selected);
        for (BlockLayoutEngine.BlockLayout bl : cdl.blocks) {
            renderBlock(rc, bl, false);
        }
    }

    private void renderCustomDefHeaderOnly(IRenderContext rc, BlockLayoutEngine.CustomDefLayout cdl, boolean selected) {
        Rect cap = cdl.hatCapBounds;
        Rect hdr = cdl.hatHeaderBounds;
        int hatFill = 0xFF7E3AF2;
        BlockShapeRenderer.fillHatBlock(rc, cap.x, cap.y, hdr.w, cap.h, hdr.h, hatFill, true);
        if (selected) {
            rc.drawBorder(hdr.x, hdr.y, hdr.w, hdr.h, 0xFF00D4FF, 2);
        }
        for (BlockLayoutEngine.TextSegment seg : cdl.labels) {
            rc.drawText(seg.text, seg.x, seg.y, seg.color, true);
        }
        for (ParamSlot slot : cdl.paramSlots) {
            renderParamSlot(rc, slot, 0xFF5B21B6, false, false);
        }
    }

    private boolean isDraggedCustomDef(EditorCustomDef def) {
        return dragActivated && dragKind == DragKind.CUSTOM_DEF_HAT && draggedCustomDef == def;
    }

    private void renderThreadHeaderOnly(IRenderContext rc, BlockLayoutEngine.ThreadLayout tl, boolean selected) {
        Rect cap = tl.hatCapBounds;
        Rect hdr = tl.hatHeaderBounds;
        int hatFill = 0xFFD97706;
        BlockShapeRenderer.fillHatBlock(rc, cap.x, cap.y, hdr.w, cap.h, hdr.h, hatFill, true);
        if (selected) {
            rc.drawBorder(hdr.x, hdr.y, hdr.w, hdr.h, 0xFF00D4FF, 2);
        }

        for (BlockLayoutEngine.TextSegment seg : tl.labels) {
            rc.drawText(seg.text, seg.x, seg.y, seg.color, true);
        }
        for (BlockLayoutEngine.ExprLayout el : tl.exprLayouts) {
            renderExprLayout(rc, el, false, false);
        }
        for (ParamSlot slot : tl.paramSlots) {
            if (slot.getKind() != ParamSlot.ParamKind.EXPR_SLOT) {
                renderParamSlot(rc, slot, 0xFF78350F, false, false);
            }
        }
    }

    private void renderBlock(IRenderContext rc, BlockLayoutEngine.BlockLayout bl, boolean dimmed) {
        boolean hasIssue = !dimmed && lastValidationReport.hasBlockIssue(bl.block.getId());
        boolean isSelected = isBlockSelected(bl.block);
        int rawColor = hasIssue ? 0xFF7F1D1D : bl.block.getCategoryColor();
        int baseColor = dimmed ? muteColor(rawColor) : rawColor;
        Rect hdr = bl.headerBounds;
        boolean hasBottomTab = !bl.block.isCBlock() && !bl.block.isTerminator();

        BlockShapeRenderer.fillStackBlock(rc, hdr.x, hdr.y, hdr.w, hdr.h, baseColor, true, hasBottomTab);

        if (bl.block.isCBlock()) {
            int spineH = bl.totalBounds.h - hdr.h;
            if (spineH > 0) {
                rc.fillRect(hdr.x, hdr.bottom(), BlockLayoutEngine.C_SPINE_WIDTH, spineH, baseColor);
                rc.fillRect(hdr.x, hdr.bottom(), 1, spineH, BlockShapeRenderer.darken(baseColor, 0.30f));
            }
            if (bl.elseBarBounds != null) {
                Rect eb = bl.elseBarBounds;
                BlockShapeRenderer.fillStackBlock(rc, eb.x, eb.y, eb.w, eb.h, baseColor, false, true);
                rc.drawText("else", eb.x + 12, BlockShapeRenderer.centerTextY(eb.y, eb.h, rc), dimmed ? 0xFFCBD5E1 : 0xFFF8FAFC, true);
            }
            if (bl.footerBounds != null) {
                Rect fb = bl.footerBounds;
                BlockShapeRenderer.fillStackBlock(rc, fb.x, fb.y, fb.w, fb.h, baseColor, false, true);
            }
        }

        if (hasIssue || isSelected) {
            int selC = hasIssue ? 0xFFEF4444 : 0xFF00D4FF;
            if (bl.block.isCBlock() && bl.footerBounds != null) {
                Rect fb = bl.footerBounds;
                int spineX = hdr.x + BlockLayoutEngine.C_SPINE_WIDTH;
                int totalBottom = fb.bottom();
                rc.fillRect(hdr.x, hdr.y, hdr.w, 2, selC);
                rc.fillRect(hdr.x, hdr.y, 2, totalBottom - hdr.y, selC);
                rc.fillRect(hdr.right() - 2, hdr.y, 2, hdr.h, selC);
                if (hdr.w > BlockLayoutEngine.C_SPINE_WIDTH) {
                    rc.fillRect(spineX - 2, hdr.bottom() - 2, hdr.right() - spineX + 2, 2, selC);
                }
                int innerH = fb.y - hdr.bottom();
                if (innerH > 0) {
                    rc.fillRect(spineX - 2, hdr.bottom(), 2, innerH, selC);
                }
                if (fb.w > BlockLayoutEngine.C_SPINE_WIDTH) {
                    rc.fillRect(spineX - 2, fb.y, fb.right() - spineX + 2, 2, selC);
                }
                rc.fillRect(fb.right() - 2, fb.y, 2, fb.h, selC);
                rc.fillRect(fb.x, totalBottom - 2, fb.w, 2, selC);
            } else {
                rc.drawBorder(hdr.x, hdr.y, hdr.w, hdr.h, selC, 2);
            }
        }

        for (BlockLayoutEngine.TextSegment seg : bl.labels) {
            int textColor = dimmed ? BlockShapeRenderer.scaleAlpha(seg.color, 0.72f) : seg.color;
            rc.drawText(seg.text, seg.x, seg.y, textColor, !dimmed);
        }
        for (BlockLayoutEngine.ExprLayout el : bl.exprLayouts) {
            renderExprLayout(rc, el, hasIssue, dimmed);
        }
        for (ParamSlot slot : bl.paramSlots) {
            if (slot.getKind() != ParamSlot.ParamKind.EXPR_SLOT) {
                renderParamSlot(rc, slot, 0xFF1A2230, hasIssue, dimmed);
            }
        }
    }

    private void renderExprLayout(IRenderContext rc, BlockLayoutEngine.ExprLayout el, boolean blockHasIssue, boolean dimmed) {
        Rect r = el.bounds;
        int fill = blockHasIssue ? 0xFF450A0A : (dimmed ? muteColor(el.fillColor) : el.fillColor);
        int border = blockHasIssue ? 0xFFF87171 : el.borderColor;
        BlockShapeRenderer.fillSlotShape(rc, el.shape, r.x, r.y, r.w, r.h, fill, border);

        for (BlockLayoutEngine.TextSegment seg : el.labels) {
            int c = dimmed ? BlockShapeRenderer.scaleAlpha(seg.color, 0.75f) : seg.color;
            rc.drawText(seg.text, seg.x, seg.y, c, false);
        }
        if (el.editingLive) {
            String txt = el.editText == null ? "" : el.editText;
            if (el.editSelectAll && !txt.isEmpty()) {
                int selW = Math.max(4, rc.measureTextWidth(txt) + 2);
                rc.fillRect(el.editTextX - 1, r.y + 2, selW, Math.max(4, r.h - 4), 0xAA3B82F6);
            }
            rc.drawText(txt, el.editTextX, el.editTextY, 0xFFFFFFFF, false);
            if (el.editingLive && inlineEditor.isCaretVisible() && !el.editSelectAll) {
                int cur = Math.max(0, Math.min(txt.length(), el.editCursor));
                int cx = el.editTextX + rc.measureTextWidth(txt.substring(0, cur));
                rc.fillRect(cx, r.y + 3, 1, Math.max(4, r.h - 6), 0xFFFFFFFF);
            }
        }
        for (BlockLayoutEngine.ExprLayout child : el.childExprs) {
            renderExprLayout(rc, child, blockHasIssue, dimmed);
        }
        for (ParamSlot slot : el.ownSlots) {
            if (slot.getKind() != ParamSlot.ParamKind.EXPR_SLOT) {
                renderParamSlot(rc, slot, BlockLayoutEngine.EMPTY_SLOT_FILL, blockHasIssue, dimmed);
            }
        }
    }

    private void renderParamSlot(IRenderContext rc, ParamSlot slot, int chipBg, boolean blockHasIssue, boolean dimmed) {
        Rect r = slot.getBounds();
        boolean editingThis = slot.isEditingLive() && inlineEditor.isActive();
        String text = editingThis ? inlineEditor.getText() : slot.getTextValue();
        if (text == null) {
            text = "";
        }
        if (slot.getKind() == ParamSlot.ParamKind.KEY_CAPTURE) {
            boolean capturing = isKeyCaptureActive() && matchesActiveKeyCapture(slot);
            boolean hovered = !capturing && slot.getBounds().contains(
                    viewport.screenToWorldX(lastRenderMouseX, getCanvasLeft()),
                    viewport.screenToWorldY(lastRenderMouseY, 0));
            String raw = slot.getTextValue();
            String label = capturing
                    ? (keyCaptureChordTokens.isEmpty() ? "请按键..." : UiKeyCodes.normalizeCombo(keyCaptureChordTokens))
                    : ((raw == null || raw.isEmpty()) ? "未设置" : raw);
            int bg = blockHasIssue ? 0xFF450A0A : (capturing ? 0xFF1E2A38 : (hovered ? 0xFF232933 : 0xFF181C22));
            int border = blockHasIssue ? 0xFFF87171 : (capturing ? 0xFF38BDF8 : (hovered ? 0xFF475569 : 0xFF0D1014));
            if (dimmed && !capturing && !blockHasIssue) {
                bg = muteColor(bg);
                border = muteColor(border);
            }
            rc.fillRect(r.x, r.y, r.w, r.h, bg);
            rc.drawBorder(r.x, r.y, r.w, r.h, border, 1);
            int tw = rc.measureTextWidth(label);
            int tx = r.x + Math.max(4, (r.w - tw) / 2);
            int tc = capturing ? 0xFF7DD3FC : (dimmed ? 0xFFCBD5E1 : 0xFFF8FAFC);
            rc.drawText(label, tx, BlockShapeRenderer.centerTextY(r.y, r.h, rc), tc, false);
            return;
        }
        if (slot.getKind() == ParamSlot.ParamKind.DROPDOWN) {
            boolean expanded = isDropdownOpen() && matchesActiveDropdown(slot);
            boolean hovered = !expanded && slot.getBounds().contains(
                    viewport.screenToWorldX(lastRenderMouseX, getCanvasLeft()),
                    viewport.screenToWorldY(lastRenderMouseY, 0));
            InfoCatalog.Option cur = InfoCatalog.findOption(slot.getDropdownOptions(), slot.getTextValue());
            String label = cur == null ? "..." : cur.label;
            InfoCatalog.BadgeKind badge = cur == null ? InfoCatalog.BadgeKind.ENUM : cur.badge;
            boolean hasBadge = badge != InfoCatalog.BadgeKind.ENUM;
            boolean squareBlockSlot = slot.getParentExpr() == null;

            int bg = blockHasIssue ? 0xFF450A0A : (expanded ? 0xFF1E2228 : (hovered ? 0xFF232933 : 0xFF181C22));
            int border = blockHasIssue ? 0xFFF87171 : (expanded ? 0xFF38BDF8 : (hovered ? 0xFF475569 : 0xFF0D1014));
            if (dimmed && !expanded && !blockHasIssue) {
                bg = muteColor(bg);
                border = muteColor(border);
            }
            if (squareBlockSlot) {
                // Sharp rectangular recessed trigger for SQUARE statement blocks (BLOCK_DESIGN_SPEC.md §5.5)
                if (!expanded) {
                    rc.fillRect(r.x, r.y, r.w, r.h, bg);
                    rc.drawBorder(r.x, r.y, r.w, r.h, border, 1);
                } else if (!dropdownFlippedUp) {
                    rc.fillRect(r.x + 1, r.y + 1, Math.max(0, r.w - 2), Math.max(0, r.h - 1), bg);
                    rc.fillRect(r.x, r.y, r.w, 1, border);
                    rc.fillRect(r.x, r.y, 1, r.h, border);
                    rc.fillRect(r.right() - 1, r.y, 1, r.h, border);
                } else {
                    rc.fillRect(r.x + 1, r.y, Math.max(0, r.w - 2), Math.max(0, r.h - 1), bg);
                    rc.fillRect(r.x, r.bottom() - 1, r.w, 1, border);
                    rc.fillRect(r.x, r.y, 1, r.h, border);
                    rc.fillRect(r.right() - 1, r.y, 1, r.h, border);
                }
            } else {
                // 1px chamfered recessed trigger contour for CAPSULE/DIAMOND exprs (BLOCK_DESIGN_SPEC.md §5.2)
                if (!expanded) {
                    rc.fillRect(r.x + 1, r.y + 1, Math.max(0, r.w - 2), Math.max(0, r.h - 2), bg);
                    rc.fillRect(r.x + 1, r.y, Math.max(0, r.w - 2), 1, border);
                    rc.fillRect(r.x + 1, r.bottom() - 1, Math.max(0, r.w - 2), 1, border);
                    rc.fillRect(r.x, r.y + 1, 1, Math.max(0, r.h - 2), border);
                    rc.fillRect(r.right() - 1, r.y + 1, 1, Math.max(0, r.h - 2), border);
                } else if (!dropdownFlippedUp) {
                    rc.fillRect(r.x + 1, r.y + 1, Math.max(0, r.w - 2), Math.max(0, r.h - 1), bg);
                    rc.fillRect(r.x + 1, r.y, Math.max(0, r.w - 2), 1, border);
                    rc.fillRect(r.x, r.y + 1, 1, Math.max(0, r.h - 1), border);
                    rc.fillRect(r.right() - 1, r.y + 1, 1, Math.max(0, r.h - 1), border);
                } else {
                    rc.fillRect(r.x + 1, r.y, Math.max(0, r.w - 2), Math.max(0, r.h - 1), bg);
                    rc.fillRect(r.x + 1, r.bottom() - 1, Math.max(0, r.w - 2), 1, border);
                    rc.fillRect(r.x, r.y, 1, Math.max(0, r.h - 1), border);
                    rc.fillRect(r.right() - 1, r.y, 1, Math.max(0, r.h - 1), border);
                }
            }

            int cx = r.x + 3;
            if (hasBadge) {
                UiIcons.drawTypeBadge(rc, cx, r.y + (r.h - 9) / 2, badge, dimmed && !expanded);
                cx += 13;
            }
            int tc = dimmed && !expanded ? 0xFFCBD5E1 : 0xFFF8FAFC;
            rc.drawText(label, cx, BlockShapeRenderer.centerTextY(r.y, r.h, rc), tc, false);
            int chevronColor = dimmed && !expanded ? 0xFF94A3B8 : (hovered || expanded ? 0xFFFFFFFF : 0xFFCBD5E1);
            UiIcons.drawChevron(rc, r.right() - 9, r.y + (r.h - 3) / 2, expanded, chevronColor);
            return;
        }
        if (slot.getKind() == ParamSlot.ParamKind.COMPACT_ACTION) {
            String sym = text.isEmpty() ? "+" : text;
            boolean hovered = !dimmed && slot.getBounds().contains(
                    viewport.screenToWorldX(lastRenderMouseX, getCanvasLeft()),
                    viewport.screenToWorldY(lastRenderMouseY, 0));
            boolean pressed = (pressedSlot == slot);
            int baseColor = slot.getParentExpr() != null
                    ? BlockShapeRenderer.darken(slot.getParentExpr().getCategoryColor(), 0.22f)
                    : (slot.getOwnerBlock() != null
                        ? BlockShapeRenderer.darken(slot.getOwnerBlock().getCategoryColor(), 0.22f)
                        : 0xFF253244);
            int btnBg = blockHasIssue ? 0xFF7F1D1D : (dimmed ? 0xFF2B3442 : baseColor);
            int textColor = dimmed ? 0xFFCBD5E1 : 0xFFFFFFFF;
            BlockShapeRenderer.drawTactileButton(rc, r.x, r.y, r.w, r.h, sym, btnBg, textColor, pressed, hovered);
            return;
        }
        if (slot.getKind() == ParamSlot.ParamKind.ENUM_CYCLE || slot.getKind() == ParamSlot.ParamKind.BOOL_TOGGLE) {
            String btnText = text.isEmpty() ? "..." : text;
            int btnBg = blockHasIssue ? 0xFF7F1D1D : (dimmed ? 0xFF2B3442 : chipBg);
            boolean pressed = (pressedSlot == slot);
            boolean active = slot.getKind() == ParamSlot.ParamKind.BOOL_TOGGLE && btnText.endsWith("ON");
            int textColor = dimmed ? 0xFFCBD5E1 : (active ? 0xFF86EFAC : 0xFFF8FAFC);
            BlockShapeRenderer.drawTactileButton(rc, r.x, r.y, r.w, r.h, btnText, btnBg, textColor, pressed, active);
            return;
        }
        if (slot.getKind() == ParamSlot.ParamKind.VAR_SLOT) {
            String rawName = text;
            boolean empty = !editingThis && rawName.trim().isEmpty();
            int varFill = blockHasIssue
                    ? 0xFF450A0A
                    : (editingThis && inlineEditor.isInvalidInput()
                        ? 0xFFDC2626
                        : (empty ? BlockLayoutEngine.EMPTY_SLOT_FILL : (slot.isListVarOnly() ? 0xFF6B5B95 : 0xFF3E8E46)));
            if (dimmed && !empty) {
                varFill = muteColor(varFill);
            }
            int varBorder = blockHasIssue
                    ? 0xFFF87171
                    : (editingThis
                        ? (inlineEditor.isInvalidInput() ? 0xFFFCA5A5 : 0xFF38BDF8)
                        : (empty ? BlockLayoutEngine.EMPTY_SLOT_BORDER : BlockShapeRenderer.darken(varFill, 0.35f)));
            BlockShapeRenderer.fillCapsule(rc, r.x, r.y, r.w, r.h, varFill, varBorder);
            if (!empty || editingThis) {
                int tw = rc.measureTextWidth(rawName);
                int tx = r.x + Math.max(4, (r.w - tw) / 2);
                int ty = BlockShapeRenderer.centerTextY(r.y, r.h, rc);
                int tc = editingThis ? 0xFFFFFFFF : (dimmed ? 0xFFCBD5E1 : 0xFFFFFFFF);
                if (editingThis && inlineEditor.isSelectAllPending() && !rawName.isEmpty()) {
                    rc.fillRect(tx - 1, r.y + 2, Math.max(4, tw + 2), Math.max(4, r.h - 4), 0xAA3B82F6);
                }
                rc.drawText(rawName, tx, ty, tc, false);
                if (editingThis && inlineEditor.isCaretVisible() && !inlineEditor.isSelectAllPending()) {
                    int cur = Math.max(0, Math.min(rawName.length(), inlineEditor.getCursor()));
                    int cx = tx + rc.measureTextWidth(rawName.substring(0, cur));
                    rc.fillRect(cx, r.y + 3, 1, Math.max(4, r.h - 6), 0xFFFFFFFF);
                }
            }
            return;
        }
        if (slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
            String localName = text.trim().isEmpty() && !editingThis ? "i" : text;
            int baseColor = 0xFFD97706;
            int fill = blockHasIssue
                    ? 0xFF450A0A
                    : (editingThis && inlineEditor.isInvalidInput()
                        ? 0xFFDC2626
                        : (dimmed ? muteColor(baseColor) : baseColor));
            int border = blockHasIssue
                    ? 0xFFF87171
                    : (editingThis ? 0xFF38BDF8 : BlockShapeRenderer.darken(fill, 0.35f));
            BlockShapeRenderer.fillCapsule(rc, r.x, r.y, r.w, r.h, fill, border);
            int tw = rc.measureTextWidth(localName);
            int tx = r.x + Math.max(4, (r.w - tw) / 2);
            int ty = BlockShapeRenderer.centerTextY(r.y, r.h, rc);
            if (editingThis && inlineEditor.isSelectAllPending() && !localName.isEmpty()) {
                rc.fillRect(tx - 1, r.y + 2, Math.max(4, tw + 2), Math.max(4, r.h - 4), 0xAA3B82F6);
            }
            rc.drawText(localName, tx, ty, dimmed ? 0xFFCBD5E1 : 0xFFFFFFFF, false);
            if (editingThis && inlineEditor.isCaretVisible() && !inlineEditor.isSelectAllPending()) {
                int cur = Math.max(0, Math.min(localName.length(), inlineEditor.getCursor()));
                int cx = tx + rc.measureTextWidth(localName.substring(0, cur));
                rc.fillRect(cx, r.y + 3, 1, Math.max(4, r.h - 6), 0xFFFFFFFF);
            }
            return;
        }
        int fill = blockHasIssue
                ? 0xFF450A0A
                : (editingThis && inlineEditor.isInvalidInput() ? 0xFFDC2626 : BlockLayoutEngine.EMPTY_SLOT_FILL);
        int border = blockHasIssue
                ? 0xFFF87171
                : (editingThis ? (inlineEditor.isInvalidInput() ? 0xFFFCA5A5 : 0xFF38BDF8) : BlockLayoutEngine.EMPTY_SLOT_BORDER);
        BlockShapeRenderer.fillCapsule(rc, r.x, r.y, r.w, r.h, fill, border);
        int tw = rc.measureTextWidth(text);
        int tx = r.x + Math.max(4, (r.w - tw) / 2);
        int textY = BlockShapeRenderer.centerTextY(r.y, r.h, rc);
        if (editingThis && inlineEditor.isSelectAllPending() && !text.isEmpty()) {
            rc.fillRect(tx - 1, r.y + 2, Math.max(4, tw + 2), Math.max(4, r.h - 4), 0xAA3B82F6);
        }
        if (!text.isEmpty()) {
            rc.drawText(text, tx, textY, editingThis ? 0xFFFFFFFF : (dimmed ? 0xFFCBD5E1 : 0xFFF8FAFC), false);
        }
        if (editingThis && inlineEditor.isCaretVisible() && !inlineEditor.isSelectAllPending()) {
            int cur = Math.max(0, Math.min(text.length(), inlineEditor.getCursor()));
            int cx = tx + rc.measureTextWidth(text.substring(0, cur));
            rc.fillRect(cx, r.y + 3, 1, Math.max(4, r.h - 6), 0xFFFFFFFF);
        }
    }

    private static int muteColor(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        int avg = (r + g + b) / 3;
        r = (r + avg * 2) / 3;
        g = (g + avg * 2) / 3;
        b = (b + avg * 2) / 3;
        r = Math.max(20, (int) (r * 0.72f));
        g = Math.max(20, (int) (g * 0.72f));
        b = Math.max(24, (int) (b * 0.72f));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void renderIconRail(IRenderContext rc, int mouseX, int mouseY) {
        rc.fillRect(0, 0, RAIL_WIDTH, screenHeight, 0xFF14171C);
        rc.fillRect(RAIL_WIDTH - 1, 0, 1, screenHeight, 0xFF252A33);
        if (dragActivated && !drawerOpen && dragKind != DragKind.NONE && dragKind != DragKind.PAN_CANVAS) {
            boolean hoverRailDelete = mouseX < getCanvasLeft();
            rc.fillRect(0, 0, RAIL_WIDTH, screenHeight, hoverRailDelete ? 0xCCDC2626 : 0x55991B1B);
            rc.drawBorder(0, 0, RAIL_WIDTH, screenHeight, hoverRailDelete ? 0xFFFCA5A5 : 0xFF7F1D1D, hoverRailDelete ? 2 : 1);
        }

        for (RailButton rb : railButtons) {
            boolean active = (rb.tab != null && rb.tab == activeRailTab && drawerOpen);
            boolean hovered = rb.bounds.contains(mouseX, mouseY);
            if (active) {
                rc.fillRect(0, rb.bounds.y, 3, rb.bounds.h, getRailTabAccent(rb.tab));
                rc.fillRect(3, rb.bounds.y, RAIL_WIDTH - 4, rb.bounds.h, 0xFF1F242D);
            } else if (hovered) {
                rc.fillRect(2, rb.bounds.y, RAIL_WIDTH - 4, rb.bounds.h, 0xFF232934);
            }

            int ix = rb.bounds.x + (rb.bounds.w - 16) / 2;
            int iy = rb.bounds.y + (rb.bounds.h - 16) / 2;
            int iconColor = active ? getRailTabAccent(rb.tab) : (hovered ? 0xFFF8FAFC : 0xFF8B949E);
            drawRailIcon(rc, rb.id, ix, iy, iconColor);

            if ("issues".equals(rb.id) && !lastValidationReport.isValid()) {
                rc.fillRect(rb.bounds.right() - 8, rb.bounds.y + 3, 5, 5, 0xFFEF4444);
            }
        }
    }

    private void drawRailIcon(IRenderContext rc, String id, int x, int y, int color) {
        if ("MENU".equals(id)) UiIcons.drawMenu(rc, x, y, color);
        else if ("SEARCH".equals(id)) UiIcons.drawSearch(rc, x, y, color);
        else if ("FLOW".equals(id)) UiIcons.drawFlow(rc, x, y, color);
        else if ("OPERATORS".equals(id)) UiIcons.drawOperators(rc, x, y, color);
        else if ("INFORMATION".equals(id)) UiIcons.drawInformation(rc, x, y, color);
        else if ("ACTIONS".equals(id)) UiIcons.drawActions(rc, x, y, color);
        else if ("VARIABLES".equals(id)) UiIcons.drawVariables(rc, x, y, color);
        else if ("LISTS".equals(id)) UiIcons.drawLists(rc, x, y, color);
        else if ("CUSTOM".equals(id)) UiIcons.drawCustom(rc, x, y, color);
        else if ("settings".equals(id)) UiIcons.drawSettings(rc, x, y, color);
        else if ("issues".equals(id)) UiIcons.drawWarning(rc, x, y, 0xFFEF4444);
    }

    private int getRailTabAccent(RailTab tab) {
        if (tab == null || tab == RailTab.MENU || tab == RailTab.SEARCH) {
            return 0xFF00A8E8;
        }
        return tab.paletteCategory.color;
    }

    private void renderDrawer(IRenderContext rc, int mouseX, int mouseY) {
        int dx = RAIL_WIDTH;
        rc.fillRect(dx, 0, DRAWER_WIDTH, screenHeight, 0xFF1B1F26);
        rc.fillRect(dx + DRAWER_WIDTH - 1, 0, 1, screenHeight, 0xFF2B313C);

        // Drawer header
        rc.fillRect(dx, 0, DRAWER_WIDTH - 1, DRAWER_HEADER_HEIGHT, 0xFF171A20);
        rc.fillRect(dx, DRAWER_HEADER_HEIGHT - 1, DRAWER_WIDTH - 1, 1, 0xFF2B313C);
        String headerTitle = activeRailTab == RailTab.MENU
                ? "菜单"
                : (activeRailTab == RailTab.SEARCH ? "搜索指令" : activeRailTab.paletteCategory.zhLabel);
        rc.drawText(headerTitle, dx + 10, BlockShapeRenderer.centerTextY(0, DRAWER_HEADER_HEIGHT, rc), 0xFFE2E8F0, false);

        boolean closeHover = drawerCloseRect.contains(mouseX, mouseY);
        rc.drawText("x", drawerCloseRect.x + 5, BlockShapeRenderer.centerTextY(drawerCloseRect.y, drawerCloseRect.h, rc),
                closeHover ? 0xFFFFFFFF : 0xFF94A3B8, false);

        // Trash drop overlay when dragging an existing canvas element near the left drawer edge
        if (shouldShowTrashOverlay(mouseX)) {
            boolean hovering = mouseX < getCanvasLeft();
            int trashFill = hovering ? 0xCCDC2626 : 0x77991B1B;
            rc.fillRect(dx + 6, DRAWER_HEADER_HEIGHT + 8, DRAWER_WIDTH - 12, screenHeight - DRAWER_HEADER_HEIGHT - 16, trashFill);
            rc.drawBorder(dx + 6, DRAWER_HEADER_HEIGHT + 8, DRAWER_WIDTH - 12, screenHeight - DRAWER_HEADER_HEIGHT - 16, 0xFFF87171, 2);
            String msg = "拖到此处删除";
            int tx = dx + (DRAWER_WIDTH - rc.measureTextWidth(msg)) / 2;
            rc.drawText(msg, tx, screenHeight / 2, 0xFFFFFFFF, true);
            return;
        }

        if (activeRailTab == RailTab.MENU) {
            renderMenuDrawer(rc, mouseX, mouseY);
        } else {
            renderPaletteDrawer(rc, mouseX, mouseY);
        }
    }

    private void renderMenuDrawer(IRenderContext rc, int mouseX, int mouseY) {
        int listTop = DRAWER_HEADER_HEIGHT + 2;
        int listH = Math.max(1, screenHeight - listTop);
        rc.enableScissor(RAIL_WIDTH, listTop, DRAWER_WIDTH - 1, listH);

        boolean nameHover = scriptNameRect.contains(mouseX, mouseY);
        rc.fillRect(scriptNameRect.x, scriptNameRect.y, scriptNameRect.w, scriptNameRect.h,
                nameHover ? 0xFF2B323F : 0xFF14171C);
        rc.drawBorder(scriptNameRect.x, scriptNameRect.y, scriptNameRect.w, scriptNameRect.h, 0xFF334155, 1);
        rc.drawText(document.getScriptName(), scriptNameRect.x + 6,
                BlockShapeRenderer.centerTextY(scriptNameRect.y, scriptNameRect.h, rc), 0xFFF8FAFC, false);

        for (DrawerButton btn : menuButtons) {
            boolean enabled = isButtonEnabled(btn.id);
            boolean hover = enabled && btn.bounds.contains(mouseX, mouseY);
            boolean pressed = enabled && btn.id.equals(pressedControlId);
            int bg = !enabled ? 0xFF20252E : (hover ? BlockShapeRenderer.brighten(btn.bgColor, 0.14f) : btn.bgColor);
            int fg = enabled ? 0xFFF8FAFC : 0xFF64748B;
            BlockShapeRenderer.drawTactileButton(rc, btn.bounds.x, btn.bounds.y, btn.bounds.w, btn.bounds.h,
                    btn.label, bg, fg, pressed, false);
        }

        if (loadListOpen) {
            for (int i = 0; i < loadScriptNames.size() && i < loadScriptRects.size(); i++) {
                Rect r = loadScriptRects.get(i);
                String name = loadScriptNames.get(i);
                boolean hover = r.contains(mouseX, mouseY);
                rc.fillRect(r.x, r.y, r.w, r.h, hover ? 0xFF2D3544 : 0xFF141820);
                int fg = name.equals(currentFileName) ? 0xFF4ADE80 : 0xFFCBD5E1;
                rc.drawText(name, r.x + 8, BlockShapeRenderer.centerTextY(r.y, r.h, rc), fg, false);
            }
        }

        rc.drawText("网格", RAIL_WIDTH + 12, BlockShapeRenderer.centerTextY(gridToggleRect.y, gridToggleRect.h, rc), 0xFFCBD5E1, false);
        rc.fillRect(gridToggleRect.x, gridToggleRect.y, gridToggleRect.w, gridToggleRect.h, 0xFF14171C);
        rc.drawBorder(gridToggleRect.x, gridToggleRect.y, gridToggleRect.w, gridToggleRect.h, 0xFF334155, 1);
        int knobW = gridToggleRect.w / 2;
        int knobX = showGrid ? (gridToggleRect.x + knobW) : gridToggleRect.x;
        BlockShapeRenderer.drawTactileButton(rc, knobX, gridToggleRect.y, knobW, gridToggleRect.h,
                "", showGrid ? 0xFF00A8E8 : 0xFF475569, 0xFFFFFFFF, "grid_toggle".equals(pressedControlId), showGrid);

        rc.disableScissor();
    }

    private void renderPaletteDrawer(IRenderContext rc, int mouseX, int mouseY) {
        boolean isSearch = (activeRailTab == RailTab.SEARCH);
        if (isSearch) {
            Rect sr = searchInputRect;
            boolean focused = searchInputFocused;
            rc.fillRect(sr.x, sr.y, sr.w, sr.h, 0xFF0F1319);
            rc.drawBorder(sr.x, sr.y, sr.w, sr.h, focused ? 0xFF38BDF8 : 0xFF334155, 1);
            int tx = sr.x + 6;
            int ty = BlockShapeRenderer.centerTextY(sr.y, sr.h, rc);
            int maxTextW = Math.max(20, sr.w - (searchQuery.isEmpty() ? 12 : 24));
            if (searchQuery.isEmpty()) {
                rc.drawText("输入中英文关键词...", tx, ty, 0xFF64748B, false);
                if (focused && ((System.currentTimeMillis() / 500L) % 2L == 0L)) {
                    rc.fillRect(tx, sr.y + 4, 1, Math.max(6, sr.h - 8), 0xFF38BDF8);
                }
            } else {
                String disp = searchQuery;
                while (!disp.isEmpty() && rc.measureTextWidth(disp) > maxTextW) {
                    disp = disp.substring(1);
                }
                rc.drawText(disp, tx, ty, 0xFFF8FAFC, false);
                if (focused && ((System.currentTimeMillis() / 500L) % 2L == 0L)) {
                    int cx = tx + rc.measureTextWidth(disp);
                    rc.fillRect(cx, sr.y + 4, 1, Math.max(6, sr.h - 8), 0xFF38BDF8);
                }
                boolean clrHover = searchClearRect.contains(mouseX, mouseY);
                rc.drawText("x", searchClearRect.x + 4,
                        BlockShapeRenderer.centerTextY(searchClearRect.y, searchClearRect.h, rc),
                        clrHover ? 0xFFFFFFFF : 0xFF94A3B8, false);
            }
        }

        int listTop = isSearch ? (DRAWER_HEADER_HEIGHT + 34) : (DRAWER_HEADER_HEIGHT + 4);
        int listBottom = getPaletteListBottom();
        int listH = Math.max(1, listBottom - listTop);
        rc.enableScissor(RAIL_WIDTH, listTop, DRAWER_WIDTH - 1, listH);

        if (isSearch && paletteButtons.isEmpty()) {
            String hint = searchQuery.trim().isEmpty()
                    ? "支持中英文与下拉项搜索"
                    : "未找到匹配指令";
            String subHint = searchQuery.trim().isEmpty()
                    ? "如：饥饿、破坏、视角、for"
                    : "";
            rc.drawText(hint, RAIL_WIDTH + 10, listTop + 12, 0xFF94A3B8, false);
            if (!subHint.isEmpty()) {
                rc.drawText(subHint, RAIL_WIDTH + 10, listTop + 26, 0xFF64748B, false);
            }
        }

        for (PaletteButton pb : paletteButtons) {
            Rect r = pb.bounds;
            if (r.bottom() < listTop || r.y > listBottom) {
                continue;
            }
            boolean hovered = r.contains(mouseX, mouseY);
            boolean locked = isPaletteEntryLocked(pb.entry);

            rc.pushMatrix();
            rc.translate(r.x, r.y);
            if (pb.previewScale < 0.999f) {
                rc.scale(pb.previewScale, pb.previewScale);
            }
            if (pb.previewThread != null) {
                renderThreadHeaderOnly(rc, pb.previewThread, hovered && !locked);
            } else if (pb.previewBlocks != null) {
                for (BlockLayoutEngine.BlockLayout bl : pb.previewBlocks) {
                    renderBlock(rc, bl, locked);
                }
            } else if (pb.previewExpr != null) {
                renderExprLayout(rc, pb.previewExpr, false, locked);
            }
            rc.popMatrix();

            if (hovered) {
                rc.drawBorder(r.x - 1, r.y - 1, r.w + 2, r.h + 2, locked ? 0x5594A3B8 : 0x88FFFFFF, 1);
            }
        }

        for (VarManageButton vmb : varManageButtons) {
            Rect vr = vmb.bounds;
            if (vr.bottom() < listTop || vr.y > listBottom) {
                continue;
            }
            boolean hoverBtn = vr.contains(mouseX, mouseY);
            if (hoverBtn) {
                rc.fillRect(vr.x, vr.y, vr.w, vr.h, 0xFF2B313C);
                rc.drawBorder(vr.x, vr.y, vr.w, vr.h, 0xFF475569, 1);
            }
            int fg = hoverBtn ? 0xFFFFFFFF : 0xFF94A3B8;
            UiIcons.drawPencil(rc, vr.x, vr.y, fg);
        }

        if (creatingVarActive && isVarOrListTab()) {
            int chipFill = creatingVarIsList ? 0xFF6B5B95 : 0xFF3E8E46;
            BlockShapeRenderer.fillCapsule(
                    rc,
                    creatingVarChipRect.x,
                    creatingVarChipRect.y,
                    creatingVarChipRect.w,
                    creatingVarChipRect.h,
                    chipFill,
                    0xFF38BDF8
            );
        }

        rc.disableScissor();

        if (isVarOrListTab()) {
            int fy = screenHeight - DRAWER_ADD_FOOTER_HEIGHT;
            rc.fillRect(RAIL_WIDTH, fy, DRAWER_WIDTH - 1, DRAWER_ADD_FOOTER_HEIGHT, 0xFF171A20);
            rc.fillRect(RAIL_WIDTH, fy, DRAWER_WIDTH - 1, 1, 0xFF2B313C);
            boolean hover = addVariableButtonRect.contains(mouseX, mouseY);
            boolean pressed = "add_var_plus".equals(pressedControlId);
            int bg = activeRailTab == RailTab.LISTS ? 0xFF6B5B95 : 0xFFC86A28;
            if (hover) {
                bg = BlockShapeRenderer.brighten(bg, 0.14f);
            }
            BlockShapeRenderer.drawTactileButton(
                    rc,
                    addVariableButtonRect.x,
                    addVariableButtonRect.y,
                    addVariableButtonRect.w,
                    addVariableButtonRect.h,
                    "+",
                    bg,
                    0xFFFFFFFF,
                    pressed,
                    hover
            );
        } else if (activeRailTab == RailTab.CUSTOM) {
            int fy = screenHeight - DRAWER_ADD_FOOTER_HEIGHT;
            rc.fillRect(RAIL_WIDTH, fy, DRAWER_WIDTH - 1, DRAWER_ADD_FOOTER_HEIGHT, 0xFF171A20);
            rc.fillRect(RAIL_WIDTH, fy, DRAWER_WIDTH - 1, 1, 0xFF2B313C);
            boolean hover = createCustomButtonRect.contains(mouseX, mouseY);
            boolean pressed = "create_custom_btn".equals(pressedControlId);
            int bg = hover ? 0xFF38BDF8 : 0xFF00A8E8;
            BlockShapeRenderer.drawTactileButton(
                    rc,
                    createCustomButtonRect.x,
                    createCustomButtonRect.y,
                    createCustomButtonRect.w,
                    createCustomButtonRect.h,
                    "创建自定义指令",
                    bg,
                    0xFFFFFFFF,
                    pressed,
                    hover
            );
        }
    }

    private void renderTooltipCard(IRenderContext rc) {
        int maxTextW = 190;
        int fontH = Math.max(9, rc.getFontHeight());
        List<String> wrappedDesc = hoveredTooltipDescription == null
                ? Collections.<String>emptyList()
                : wrapText(rc, hoveredTooltipDescription, maxTextW);

        int contentW = rc.measureTextWidth(hoveredTooltipTitle);
        for (String line : wrappedDesc) {
            contentW = Math.max(contentW, rc.measureTextWidth(line));
        }

        int cardW = contentW + 16;
        int cardH = 12 + fontH + (wrappedDesc.isEmpty() ? 0 : (4 + wrappedDesc.size() * (fontH + 2)));
        int tx = (hoveredPaletteEntry != null) ? (getCanvasLeft() + 8) : (RAIL_WIDTH + 6);
        if (tx + cardW > screenWidth - 8) {
            tx = Math.max(8, screenWidth - cardW - 8);
        }
        int ty = Math.max(8, Math.min(screenHeight - cardH - 8, hoveredAnchorY));

        rc.nextLayer();
        rc.fillRect(tx + 1, ty + 1, Math.max(0, cardW - 2), Math.max(0, cardH - 2), 0xF210141A);
        rc.nextLayer();
        rc.drawBorder(tx, ty, cardW, cardH, 0xFF00A8E8, 1);
        rc.drawText(hoveredTooltipTitle, tx + 8, ty + 6, 0xFF38BDF8, true);

        int lineY = ty + 6 + fontH + 4;
        for (String line : wrappedDesc) {
            rc.drawText(line, tx + 8, lineY, 0xFFE2E8F0, false);
            lineY += fontH + 2;
        }
    }

    private static List<String> wrapText(IRenderContext rc, String text, int maxWidth) {
        List<String> lines = new ArrayList<String>();
        if (text == null || text.isEmpty()) {
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                lines.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(c);
            if (rc.measureTextWidth(current.toString()) > maxWidth && current.length() > 1) {
                current.setLength(current.length() - 1);
                lines.add(current.toString());
                current.setLength(0);
                current.append(c);
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    private void renderQuickFixPopup(IRenderContext rc, int mouseX, int mouseY) {
        Rect r = quickFixPopupRect;
        rc.nextLayer();
        rc.fillRect(r.x, r.y, r.w, r.h, 0xF0111827);
        rc.nextLayer();
        rc.drawBorder(r.x, r.y, r.w, r.h, 0xFFEF4444, 1);

        int fontH = Math.max(9, rc.getFontHeight());
        rc.drawText("Preflight Issue: " + activeQuickFixIssue.getMessage(), r.x + 8, r.y + 6, 0xFFFCA5A5, true);
        rc.drawText("Invalid: " + activeQuickFixIssue.getInvalidValue(), r.x + 8, r.y + 8 + fontH, 0xFFE2E8F0, false);

        boolean raHover = quickFixReplaceAllRect.contains(mouseX, mouseY);
        rc.fillRect(quickFixReplaceAllRect.x, quickFixReplaceAllRect.y, quickFixReplaceAllRect.w, quickFixReplaceAllRect.h,
                quickFixReplaceAll ? 0xFF2563EB : (raHover ? 0xFF334155 : 0xFF1E293B));
        rc.drawBorder(quickFixReplaceAllRect.x, quickFixReplaceAllRect.y, quickFixReplaceAllRect.w, quickFixReplaceAllRect.h,
                0xFF64748B, 1);
        rc.drawText(quickFixReplaceAll ? "[x] Replace all matching" : "[ ] Replace all matching",
                quickFixReplaceAllRect.x + 6,
                quickFixReplaceAllRect.y + (quickFixReplaceAllRect.h - fontH) / 2,
                0xFFF8FAFC,
                false);

        List<String> suggestions = activeQuickFixIssue.getSuggestions();
        if (suggestions.isEmpty()) {
            String emptyHint = activeQuickFixIssue.getKind() == ValidationIssue.IssueKind.INVALID_COMMAND_SYNTAX
                    ? "请单击指令槽修改命令文本"
                    : "No close registry IDs found. Edit ID inline.";
            rc.drawText(emptyHint, r.x + 8, quickFixReplaceAllRect.bottom() + 6, 0xFF94A3B8, false);
        } else {
            for (int i = 0; i < quickFixSuggestionRects.size() && i < suggestions.size(); i++) {
                Rect sr = quickFixSuggestionRects.get(i);
                boolean hover = sr.contains(mouseX, mouseY);
                rc.fillRect(sr.x, sr.y, sr.w, sr.h, hover ? 0xFF166534 : 0xFF1E293B);
                rc.drawBorder(sr.x, sr.y, sr.w, sr.h, 0xFF4ADE80, 1);
                rc.drawText("-> " + suggestions.get(i), sr.x + 6, sr.y + (sr.h - fontH) / 2, 0xFFE2E8F0, false);
            }
        }
    }

    private void renderInlineEditor(IRenderContext rc) {
        boolean invalid = inlineEditor.isInvalidInput()
                || (activeSuggestCategory == GameIdCategory.COMMAND && activeCommandAssist.hasError());
        if (liveEditCanvasActive) {
            Rect liveBounds = inlineEditor.getScreenBounds();
            if (activeSuggestCategory == GameIdCategory.COMMAND && activeCommandAssist.hasError() && liveBounds != null) {
                rc.drawBorder(liveBounds.x - 1, liveBounds.y - 1, liveBounds.w + 2, liveBounds.h + 2, 0xFFEF4444, 1);
            }
            if (inlineEditor.isInvalidInput() && !inlineEditor.getValidationMessage().isEmpty()) {
                renderTopValidationBanner(rc, inlineEditor.getValidationMessage());
            }
            return;
        }
        Rect r = inlineEditor.getScreenBounds();
        if (r == null) {
            return;
        }
        String text = inlineEditor.getText();
        int boxW = Math.max(r.w, rc.measureTextWidth(text) + 18);
        int bg = invalid ? 0xFF7F1D1D : 0xFF020617;
        int border = invalid ? 0xFFEF4444 : 0xFF00A8E8;
        BlockShapeRenderer.fillSlotShape(rc, inlineEditShape, r.x, r.y, boxW, r.h, bg, border);
        int textX = r.x + (inlineEditShape == ParamSlot.SlotShape.CAPSULE ? 6 : 4);
        int textY = BlockShapeRenderer.centerTextY(r.y, r.h, rc);

        if (inlineEditor.isSelectAllPending() && !text.isEmpty()) {
            int selW = Math.max(4, rc.measureTextWidth(text) + 2);
            rc.fillRect(textX - 1, r.y + 2, selW, Math.max(4, r.h - 4), 0x992563EB);
        }

        rc.drawText(text, textX, textY, 0xFFFFFFFF, false);

        if (!inlineEditor.isSelectAllPending() && inlineEditor.isCaretVisible()) {
            int cursor = Math.max(0, Math.min(text.length(), inlineEditor.getCursor()));
            int caretX = textX + rc.measureTextWidth(text.substring(0, cursor));
            rc.fillRect(caretX, r.y + 2, 1, Math.max(4, r.h - 4), border);
        }

        if (invalid && !inlineEditor.getValidationMessage().isEmpty()) {
            renderTopValidationBanner(rc, inlineEditor.getValidationMessage());
        }
    }

    private void renderTopValidationBanner(IRenderContext rc, String warn) {
        int warnW = rc.measureTextWidth(warn) + 18;
        int warnX = Math.max(8, (screenWidth - warnW) / 2);
        int warnY = 6;
        rc.nextLayer();
        rc.fillRect(warnX, warnY, warnW, 20, 0xE6DC2626);
        rc.nextLayer();
        rc.drawBorder(warnX, warnY, warnW, 20, 0xFFFCA5A5, 1);
        rc.drawText(warn, warnX + 9, BlockShapeRenderer.centerTextY(warnY, 20, rc), 0xFFFFFFFF, true);
    }

    private boolean shouldShowTrashOverlay(double mouseX) {
        return dragActivated
                && (dragKind == DragKind.CANVAS_BLOCK
                || dragKind == DragKind.CANVAS_EXPR
                || dragKind == DragKind.SLOT_EXPR
                || dragKind == DragKind.THREAD_HAT
                || dragKind == DragKind.MULTI_GROUP)
                && mouseX < getCanvasLeft() + 72;
    }

    private static void renderBlockTrashTint(IRenderContext rc, BlockLayoutEngine.BlockLayout bl) {
        Rect hdr = bl.headerBounds;
        rc.fillRect(hdr.x, hdr.y, hdr.w, hdr.h, 0x55EF4444);
        rc.drawBorder(hdr.x, hdr.y, hdr.w, hdr.h, 0xFFF87171, 1);
        if (bl.block.isCBlock() && bl.footerBounds != null) {
            Rect fb = bl.footerBounds;
            int spineH = fb.y - hdr.bottom();
            if (spineH > 0) {
                rc.fillRect(hdr.x, hdr.bottom(), BlockLayoutEngine.C_SPINE_WIDTH, spineH, 0x55EF4444);
                rc.drawBorder(hdr.x, hdr.bottom(), BlockLayoutEngine.C_SPINE_WIDTH, spineH, 0xFFF87171, 1);
            }
            rc.fillRect(fb.x, fb.y, fb.w, fb.h, 0x55EF4444);
            rc.drawBorder(fb.x, fb.y, fb.w, fb.h, 0xFFF87171, 1);
        }
    }

    private void renderDragGhost(IRenderContext rc, int mouseX, int mouseY) {
        rc.nextLayer();
        boolean isCanvasDrag = dragKind == DragKind.THREAD_HAT
                || dragKind == DragKind.CUSTOM_DEF_HAT
                || dragKind == DragKind.CANVAS_BLOCK
                || dragKind == DragKind.CANVAS_EXPR
                || dragKind == DragKind.SLOT_EXPR
                || dragKind == DragKind.MULTI_GROUP;
        boolean trashWarning = isCanvasDrag && mouseX < getCanvasLeft();
        if (dragKind == DragKind.CUSTOM_DEF_HAT && draggedCustomDef != null) {
            rc.pushMatrix();
            rc.translate((float) (getCanvasLeft() + viewport.getPanX()), (float) viewport.getPanY());
            rc.scale(viewport.getZoom(), viewport.getZoom());
            BlockLayoutEngine.CustomDefLayout found = null;
            if (lastLayout != null) {
                for (BlockLayoutEngine.CustomDefLayout cdl : lastLayout.customDefs) {
                    if (cdl.customDef == draggedCustomDef) {
                        found = cdl;
                        break;
                    }
                }
            }
            if (found != null) {
                renderCustomDef(rc, found);
                if (trashWarning) {
                    rc.fillRect(found.hatCapBounds.x, found.hatCapBounds.y, found.hatCapBounds.w, found.hatCapBounds.h, 0x55EF4444);
                    rc.fillRect(found.hatHeaderBounds.x, found.hatHeaderBounds.y, found.hatHeaderBounds.w, found.hatHeaderBounds.h, 0x55EF4444);
                    rc.drawBorder(found.hatHeaderBounds.x, found.hatHeaderBounds.y, found.hatHeaderBounds.w, found.hatHeaderBounds.h, 0xFFF87171, 1);
                    for (BlockLayoutEngine.BlockLayout bl : found.blocks) {
                        renderBlockTrashTint(rc, bl);
                    }
                }
            } else {
                BlockLayoutEngine.CustomDefLayout cdl = layoutEngine.layoutCustomDefPreview(draggedCustomDef, rc);
                renderCustomDefHeaderOnly(rc, cdl, true);
            }
            rc.popMatrix();
            return;
        }
        if (dragKind == DragKind.MULTI_GROUP) {
            if (trashWarning && lastLayout != null) {
                rc.pushMatrix();
                rc.translate((float) (getCanvasLeft() + viewport.getPanX()), (float) viewport.getPanY());
                rc.scale(viewport.getZoom(), viewport.getZoom());
                for (GroupThreadItem item : groupDragThreads) {
                    for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
                        if (tl.thread == item.thread) {
                            renderThread(rc, tl);
                            rc.fillRect(tl.hatCapBounds.x, tl.hatCapBounds.y, tl.hatCapBounds.w, tl.hatCapBounds.h, 0x55EF4444);
                            rc.fillRect(tl.hatHeaderBounds.x, tl.hatHeaderBounds.y, tl.hatHeaderBounds.w, tl.hatHeaderBounds.h, 0x55EF4444);
                            rc.drawBorder(tl.hatHeaderBounds.x, tl.hatHeaderBounds.y, tl.hatHeaderBounds.w, tl.hatHeaderBounds.h, 0xFFF87171, 1);
                            for (BlockLayoutEngine.BlockLayout bl : tl.blocks) {
                                renderBlockTrashTint(rc, bl);
                            }
                            break;
                        }
                    }
                }
                for (GroupStackItem item : groupDragStacks) {
                    for (BlockLayoutEngine.FloatingStackLayout fl : lastLayout.floatingStacks) {
                        if (fl.stack == item.stack) {
                            for (BlockLayoutEngine.BlockLayout bl : fl.blocks) {
                                renderBlock(rc, bl, false);
                                renderBlockTrashTint(rc, bl);
                            }
                            break;
                        }
                    }
                }
                for (GroupExprItem item : groupDragExprs) {
                    for (BlockLayoutEngine.FloatingExprLayout fel : lastLayout.floatingExprs) {
                        if (fel.floatingExpr == item.floatingExpr && fel.exprLayout != null) {
                            renderExprLayout(rc, fel.exprLayout, false, false);
                            BlockShapeRenderer.fillSlotShape(rc, fel.exprLayout.shape,
                                    fel.exprLayout.bounds.x, fel.exprLayout.bounds.y,
                                    fel.exprLayout.bounds.w, fel.exprLayout.bounds.h, 0x55EF4444, 0xFFF87171);
                            break;
                        }
                    }
                }
                rc.popMatrix();
            } else if (lastLayout != null) {
                rc.pushMatrix();
                rc.translate((float) (getCanvasLeft() + viewport.getPanX()), (float) viewport.getPanY());
                rc.scale(viewport.getZoom(), viewport.getZoom());
                for (GroupThreadItem item : groupDragThreads) {
                    for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
                        if (tl.thread == item.thread) {
                            renderThread(rc, tl);
                            break;
                        }
                    }
                }
                rc.popMatrix();
            }
            return;
        }
        if (dragKind == DragKind.MARQUEE_SELECT) {
            return;
        }
        if (dragKind == DragKind.THREAD_HAT && draggedThread != null) {
            BlockLayoutEngine.ThreadLayout found = null;
            if (lastLayout != null) {
                for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
                    if (tl.thread == draggedThread) {
                        found = tl;
                        break;
                    }
                }
            }
            rc.pushMatrix();
            rc.translate((float) (getCanvasLeft() + viewport.getPanX()), (float) viewport.getPanY());
            rc.scale(viewport.getZoom(), viewport.getZoom());
            if (found != null) {
                renderThread(rc, found);
                if (trashWarning) {
                    rc.fillRect(found.hatCapBounds.x, found.hatCapBounds.y, found.hatCapBounds.w, found.hatCapBounds.h, 0x55EF4444);
                    rc.fillRect(found.hatHeaderBounds.x, found.hatHeaderBounds.y, found.hatHeaderBounds.w, found.hatHeaderBounds.h, 0x55EF4444);
                    rc.drawBorder(found.hatHeaderBounds.x, found.hatHeaderBounds.y, found.hatHeaderBounds.w, found.hatHeaderBounds.h, 0xFFF87171, 1);
                    for (BlockLayoutEngine.BlockLayout bl : found.blocks) {
                        renderBlockTrashTint(rc, bl);
                    }
                }
            } else {
                BlockLayoutEngine.ThreadLayout tl = layoutEngine.layoutDragThread(draggedThread, rc);
                renderThreadHeaderOnly(rc, tl, true);
                if (trashWarning) {
                    rc.fillRect(tl.hatCapBounds.x, tl.hatCapBounds.y, tl.hatCapBounds.w, tl.hatCapBounds.h, 0x55EF4444);
                    rc.fillRect(tl.hatHeaderBounds.x, tl.hatHeaderBounds.y, tl.hatHeaderBounds.w, tl.hatHeaderBounds.h, 0x55EF4444);
                    rc.drawBorder(tl.hatHeaderBounds.x, tl.hatHeaderBounds.y, tl.hatHeaderBounds.w, tl.hatHeaderBounds.h, 0xFFF87171, 1);
                }
            }
            rc.popMatrix();
            return;
        }
        float scale = isCanvasDrag
                ? viewport.getZoom()
                : (mouseX >= getCanvasLeft() ? viewport.getZoom() : 1.0f);
        float gx = (float) (mouseX - dragGrabOffsetX * scale);
        float gy = (float) (mouseY - dragGrabOffsetY * scale);

        rc.pushMatrix();
        rc.translate(gx, gy);
        rc.scale(scale, scale);
        if ((dragKind == DragKind.PALETTE_EXPR || dragKind == DragKind.CANVAS_EXPR || dragKind == DragKind.SLOT_EXPR)
                && draggedExpr != null) {
            BlockLayoutEngine.ExprLayout el = layoutEngine.layoutPrototypeExpr(draggedExpr, 0, 0, rc);
            renderExprLayout(rc, el, false, false);
            if (trashWarning) {
                BlockShapeRenderer.fillSlotShape(rc, el.shape, el.bounds.x, el.bounds.y, el.bounds.w, el.bounds.h, 0x55EF4444, 0xFFF87171);
            }
        } else if ((dragKind == DragKind.PALETTE_BLOCK || dragKind == DragKind.CANVAS_BLOCK)
                && !draggedBlockChain.isEmpty()) {
            List<BlockLayoutEngine.BlockLayout> blocks = layoutEngine.layoutDragBlockChain(draggedBlockChain, rc);
            for (BlockLayoutEngine.BlockLayout bl : blocks) {
                renderBlock(rc, bl, false);
                if (trashWarning) {
                    renderBlockTrashTint(rc, bl);
                }
            }
        } else if (dragKind == DragKind.PALETTE_THREAD && draggedThread != null) {
            BlockLayoutEngine.ThreadLayout tl = layoutEngine.layoutDragThread(draggedThread, rc);
            renderThreadHeaderOnly(rc, tl, true);
        }
        rc.popMatrix();
    }

    private int computeCursorIndexAtScreenX(Rect screenBox, String text, double clickScreenX, boolean centered) {
        if (text == null || text.isEmpty() || screenBox == null || lastRenderContext == null) {
            return 0;
        }
        float scale = centered ? viewport.getZoom() : 1.0f;
        int tw = lastRenderContext.measureTextWidth(text);
        double scaledTw = tw * scale;
        double textStartScreenX;
        if (centered) {
            textStartScreenX = screenBox.x + Math.max(4.0 * scale, (screenBox.w - scaledTw) / 2.0);
        } else {
            textStartScreenX = screenBox.x + (inlineEditShape == ParamSlot.SlotShape.CAPSULE ? 6.0 : 4.0);
        }
        double relX = (clickScreenX - textStartScreenX) / Math.max(0.15f, scale);
        if (relX <= 0.0) {
            return 0;
        }
        int prevW = 0;
        for (int i = 1; i <= text.length(); i++) {
            int curW = lastRenderContext.measureTextWidth(text.substring(0, i));
            double mid = (prevW + curW) * 0.5;
            if (relX < mid) {
                return i - 1;
            }
            prevW = curW;
        }
        return text.length();
    }

    private void beginInlineAtClick(
            Rect screenRect,
            String initialText,
            boolean numeric,
            InlineTextEditor.CommitCallback callback
    ) {
        int cursorIdx = computeCursorIndexAtScreenX(screenRect, initialText, lastClickScreenX, liveEditCanvasActive);
        lastInlineClickTimeMs = System.currentTimeMillis();
        inlineEditor.beginAtCursor(screenRect, initialText, numeric, cursorIdx, callback);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.lastClickScreenX = mouseX;
        if (isCustomDeleteConfirmOpen()) {
            return handleCustomDeleteConfirmMouseClicked(mouseX, mouseY, button);
        }
        if (isCustomWizardOpen()) {
            return handleCustomWizardMouseClicked(mouseX, mouseY, button);
        }
        if (exitConfirmDialogOpen) {
            if (button == 0) {
                if (exitDialogSaveRect.contains(mouseX, mouseY)) {
                    exitConfirmDialogOpen = false;
                    playSound(UiSoundEvent.BUTTON_CLICK);
                    if (saveCurrentScript(true) && host != null) {
                        host.closeEditor();
                    }
                } else if (exitDialogDiscardRect.contains(mouseX, mouseY)) {
                    exitConfirmDialogOpen = false;
                    playSound(UiSoundEvent.BUTTON_CLICK);
                    if (host != null) {
                        host.closeEditor();
                    }
                } else if (exitDialogCancelRect.contains(mouseX, mouseY)) {
                    exitConfirmDialogOpen = false;
                    playSound(UiSoundEvent.BUTTON_CLICK);
                }
            }
            return true;
        }
        if (isDropdownOpen()) {
            return handleDropdownMouseClicked(mouseX, mouseY, button);
        }
        if (isKeyCaptureActive()) {
            ParamSlot activeCap = findActiveKeyCaptureSlot();
            if (activeCap != null && worldToScreenRect(activeCap.getBounds()).contains(mouseX, mouseY)) {
                return true;
            }
            cancelKeyCapture();
            playSound(UiSoundEvent.BUTTON_CLICK);
            if (activeCap != null) {
                return true;
            }
        }
        if (inlineEditor.isActive()) {
            if (isSuggestPopupOpen() && handleSuggestMouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            Rect r = inlineEditor.getScreenBounds();
            if (r != null && r.contains(mouseX, mouseY)) {
                if (button == 0) {
                    long now = System.currentTimeMillis();
                    if (now - lastInlineClickTimeMs <= 350L) {
                        inlineEditor.selectAll();
                        lastInlineClickTimeMs = 0L;
                    } else {
                        inlineEditor.setCursor(computeCursorIndexAtScreenX(
                                r, inlineEditor.getText(), mouseX, liveEditCanvasActive));
                        lastInlineClickTimeMs = now;
                    }
                }
                return true;
            }
            if (!inlineEditor.tryCommit()) {
                inlineEditor.cancel();
                playSound(UiSoundEvent.ERROR_BEEP);
            }
            clearSuggestPopup();
            clearLiveEditTarget();
            creatingVarActive = false;
            lastInlineClickTimeMs = 0L;
        }

        if (activeVarDialogName != null) {
            if (varDialogRenameRect.contains(mouseX, mouseY)) {
                final String targetName = activeVarDialogName;
                activeVarDialogName = null;
                playSound(UiSoundEvent.BUTTON_CLICK);
                clearLiveEditTarget();
                inlineEditShape = ParamSlot.SlotShape.RECT;
                Rect box = new Rect(varDialogRect.x + 10, varDialogRect.y + 28, Math.max(120, varDialogRect.w - 20), 20);
                inlineEditor.begin(box, targetName, false, new InlineTextEditor.CommitCallback() {
                    @Override
                    public void onCommit(String newValue) {
                        renameVariableGlobally(targetName, newValue);
                    }
                });
                return true;
            }
            if (varDialogDeleteRect.contains(mouseX, mouseY)) {
                String targetName = activeVarDialogName;
                activeVarDialogName = null;
                deleteVariableGlobally(targetName);
                return true;
            }
            if (varDialogCancelRect.contains(mouseX, mouseY) || !varDialogRect.contains(mouseX, mouseY)) {
                activeVarDialogName = null;
                playSound(UiSoundEvent.BUTTON_CLICK);
                if (varDialogCancelRect.contains(mouseX, mouseY)) {
                    return true;
                }
            } else {
                return true;
            }
        }

        if (activeQuickFixIssue != null) {
            if (quickFixReplaceAllRect.contains(mouseX, mouseY)) {
                quickFixReplaceAll = !quickFixReplaceAll;
                playSound(UiSoundEvent.BUTTON_CLICK);
                return true;
            }
            List<String> suggestions = activeQuickFixIssue.getSuggestions();
            for (int i = 0; i < quickFixSuggestionRects.size() && i < suggestions.size(); i++) {
                if (quickFixSuggestionRects.get(i).contains(mouseX, mouseY)) {
                    applyQuickReplace(activeQuickFixIssue, activeQuickFixBlock, suggestions.get(i), quickFixReplaceAll);
                    playSound(UiSoundEvent.SNAP_BLOCK);
                    closeQuickFix();
                    return true;
                }
            }
            if (!quickFixPopupRect.contains(mouseX, mouseY)) {
                closeQuickFix();
            } else {
                return true;
            }
        }

        // 1. Icon Rail clicks
        if (mouseX < RAIL_WIDTH) {
            for (RailButton rb : railButtons) {
                if (rb.bounds.contains(mouseX, mouseY)) {
                    handleRailButtonClick(rb);
                    return true;
                }
            }
            return true;
        }

        // 2. Open Drawer clicks
        int canvasX = getCanvasLeft();
        if (drawerOpen && mouseX < canvasX) {
            if (drawerCloseRect.contains(mouseX, mouseY)) {
                setDrawerOpenPreservingCanvas(false);
                playSound(UiSoundEvent.BUTTON_CLICK);
                return true;
            }
            if (activeRailTab == RailTab.MENU) {
                return handleMenuDrawerClick(mouseX, mouseY);
            }
            if (activeRailTab == RailTab.SEARCH) {
                if (!searchQuery.isEmpty() && searchClearRect.contains(mouseX, mouseY) && button == 0) {
                    searchQuery = "";
                    searchInputFocused = true;
                    refreshSearchResults();
                    playSound(UiSoundEvent.BUTTON_CLICK);
                    return true;
                }
                if (searchInputRect.contains(mouseX, mouseY) && button == 0) {
                    searchInputFocused = true;
                    playSound(UiSoundEvent.BUTTON_CLICK);
                    return true;
                }
                searchInputFocused = false;
            }
            if (isVarOrListTab() && addVariableButtonRect.contains(mouseX, mouseY) && button == 0) {
                pressedControlId = "add_var_plus";
                playSound(UiSoundEvent.BUTTON_CLICK);
                beginCreateVariableInline();
                return true;
            }
            if (activeRailTab == RailTab.CUSTOM && createCustomButtonRect.contains(mouseX, mouseY) && button == 0) {
                pressedControlId = "create_custom_btn";
                playSound(UiSoundEvent.BUTTON_CLICK);
                openCustomWizard();
                return true;
            }
            if (mouseY >= DRAWER_HEADER_HEIGHT && mouseY < getPaletteListBottom()) {
                if (button == 0) {
                    for (VarManageButton vmb : varManageButtons) {
                        if (vmb.bounds.contains(mouseX, mouseY)) {
                            openVariableManageDialog(vmb.varName, vmb.isList);
                            return true;
                        }
                    }
                }
                for (PaletteButton pb : paletteButtons) {
                    if (pb.bounds.contains(mouseX, mouseY)) {
                        if (button == 1 && pb.entry.getDynamicVarName() != null) {
                            openVariableManageDialog(pb.entry.getDynamicVarName(), pb.entry.isDynamicVarIsList());
                            return true;
                        }
                        if (button == 0) {
                            beginPaletteDrag(pb, mouseX, mouseY);
                            return true;
                        }
                    }
                }
            }
            return true;
        }

        // 3. Floating Zoom pill & Duplicate quick-action buttons
        if (mouseX >= canvasX && button == 0) {
            if (dupSingleButtonRect.w > 0 && dupSingleButtonRect.contains(mouseX, mouseY)) {
                pressedControlId = "dup_single";
                duplicateSelectedSingle();
                return true;
            }
            if (dupStackButtonRect.w > 0 && dupStackButtonRect.contains(mouseX, mouseY)) {
                pressedControlId = "dup_stack";
                duplicateSelectedStack();
                return true;
            }
        }
        if (zoomOutRect.contains(mouseX, mouseY)) {
            pressedControlId = "zoom_out";
            playSound(UiSoundEvent.BUTTON_CLICK);
            viewport.zoomByFactorAtCenter(1.0f / 1.2f, canvasX, 0, Math.max(1, screenWidth - canvasX), screenHeight);
            return true;
        }
        if (zoomLabelRect.contains(mouseX, mouseY)) {
            pressedControlId = "zoom_reset";
            playSound(UiSoundEvent.BUTTON_CLICK);
            viewport.reset();
            setStatus("100%", 0xFF94A3B8);
            return true;
        }
        if (zoomInRect.contains(mouseX, mouseY)) {
            pressedControlId = "zoom_in";
            playSound(UiSoundEvent.BUTTON_CLICK);
            viewport.zoomByFactorAtCenter(1.2f, canvasX, 0, Math.max(1, screenWidth - canvasX), screenHeight);
            return true;
        }
        if (zoomFitRect.contains(mouseX, mouseY)) {
            pressedControlId = "zoom_fit";
            playSound(UiSoundEvent.BUTTON_CLICK);
            fitCanvasToContent();
            return true;
        }

        // 4. Canvas world clicks
        double worldX = viewport.screenToWorldX(mouseX, canvasX);
        double worldY = viewport.screenToWorldY(mouseY, 0);

        if (button == 1 && mouseX >= canvasX) {
            dragKind = DragKind.MARQUEE_SELECT;
            dragActivated = false;
            dragStartX = mouseX;
            dragStartY = mouseY;
            marqueeCurX = mouseX;
            marqueeCurY = mouseY;
            marqueeAdditive = ctrlHeld;
            marqueeBaseThreads.clear();
            marqueeBaseBlocks.clear();
            marqueeBaseExprs.clear();
            if (marqueeAdditive) {
                marqueeBaseThreads.addAll(selectedThreads);
                marqueeBaseBlocks.addAll(selectedBlocks);
                marqueeBaseExprs.addAll(selectedFloatingExprs);
            }
            return true;
        }

        if (button == 0 && lastLayout != null) {
            if (ctrlHeld) {
                // Ctrl+Click free toggle selection across canvas elements
                for (int e = lastLayout.floatingExprs.size() - 1; e >= 0; e--) {
                    BlockLayoutEngine.FloatingExprLayout fel = lastLayout.floatingExprs.get(e);
                    if (fel.exprLayout != null && fel.exprLayout.bounds.contains(worldX, worldY)) {
                        toggleFloatingExprSelection(fel.floatingExpr);
                        playSound(UiSoundEvent.BUTTON_CLICK);
                        return true;
                    }
                }
                for (int f = lastLayout.floatingStacks.size() - 1; f >= 0; f--) {
                    BlockLayoutEngine.FloatingStackLayout fl = lastLayout.floatingStacks.get(f);
                    for (int b = fl.blocks.size() - 1; b >= 0; b--) {
                        BlockLayoutEngine.BlockLayout bl = fl.blocks.get(b);
                        if (hitBlockLayout(bl, worldX, worldY)) {
                            toggleBlockSelection(bl.block);
                            playSound(UiSoundEvent.BUTTON_CLICK);
                            return true;
                        }
                    }
                }
                for (int t = lastLayout.threads.size() - 1; t >= 0; t--) {
                    BlockLayoutEngine.ThreadLayout tl = lastLayout.threads.get(t);
                    for (int b = tl.blocks.size() - 1; b >= 0; b--) {
                        BlockLayoutEngine.BlockLayout bl = tl.blocks.get(b);
                        if (hitBlockLayout(bl, worldX, worldY)) {
                            toggleBlockSelection(bl.block);
                            playSound(UiSoundEvent.BUTTON_CLICK);
                            return true;
                        }
                    }
                    if (tl.hatCapBounds.contains(worldX, worldY) || tl.hatHeaderBounds.contains(worldX, worldY)) {
                        toggleThreadSelection(tl.thread);
                        playSound(UiSoundEvent.BUTTON_CLICK);
                        return true;
                    }
                }
                dragKind = DragKind.PAN_CANVAS;
                dragActivated = true;
                dragStartX = mouseX;
                dragStartY = mouseY;
                return true;
            }

            if (hasMultiSelection()) {
                for (int e = lastLayout.floatingExprs.size() - 1; e >= 0; e--) {
                    BlockLayoutEngine.FloatingExprLayout fel = lastLayout.floatingExprs.get(e);
                    if (fel.exprLayout != null && fel.exprLayout.bounds.contains(worldX, worldY)
                            && isFloatingExprSelected(fel.floatingExpr)) {
                        beginMultiGroupDrag(mouseX, mouseY, null, null, null, fel.floatingExpr);
                        return true;
                    }
                }
                for (int f = lastLayout.floatingStacks.size() - 1; f >= 0; f--) {
                    BlockLayoutEngine.FloatingStackLayout fl = lastLayout.floatingStacks.get(f);
                    for (int b = fl.blocks.size() - 1; b >= 0; b--) {
                        BlockLayoutEngine.BlockLayout bl = fl.blocks.get(b);
                        if (hitBlockLayout(bl, worldX, worldY) && isBlockSelected(bl.block)) {
                            beginMultiGroupDrag(mouseX, mouseY, null, bl.block, bl, null);
                            return true;
                        }
                    }
                }
                for (int t = lastLayout.threads.size() - 1; t >= 0; t--) {
                    BlockLayoutEngine.ThreadLayout tl = lastLayout.threads.get(t);
                    for (int b = tl.blocks.size() - 1; b >= 0; b--) {
                        BlockLayoutEngine.BlockLayout bl = tl.blocks.get(b);
                        if (hitBlockLayout(bl, worldX, worldY) && isBlockSelected(bl.block)) {
                            beginMultiGroupDrag(mouseX, mouseY, tl.thread, bl.block, bl, null);
                            return true;
                        }
                    }
                    if ((tl.hatCapBounds.contains(worldX, worldY) || tl.hatHeaderBounds.contains(worldX, worldY))
                            && isThreadSelected(tl.thread)) {
                        beginMultiGroupDrag(mouseX, mouseY, tl.thread, null, null, null);
                        return true;
                    }
                }
            }

            for (IssueBadge badge : issueBadges) {
                if (badge.worldBounds.contains(worldX, worldY)) {
                    playSound(UiSoundEvent.BUTTON_CLICK);
                    openQuickFix(badge.issue, badge.block);
                    return true;
                }
            }

            // Inner nested slots are appended inside allParamSlots after or we search smallest area first
            ParamSlot bestSlot = null;
            int bestArea = Integer.MAX_VALUE;
            for (int i = lastLayout.allParamSlots.size() - 1; i >= 0; i--) {
                ParamSlot slot = lastLayout.allParamSlots.get(i);
                Rect sr = slot.getBounds();
                if (sr.contains(worldX, worldY)) {
                    int area = sr.w * sr.h;
                    if (bestSlot == null || area < bestArea) {
                        bestSlot = slot;
                        bestArea = area;
                    }
                }
            }
            if (bestSlot != null) {
                if ((bestSlot.getKind() == ParamSlot.ParamKind.EXPR_SLOT && bestSlot.getExprValue() != null)
                        || (bestSlot.getKind() == ParamSlot.ParamKind.VAR_SLOT
                        && bestSlot.getTextValue() != null && !bestSlot.getTextValue().trim().isEmpty())
                        || bestSlot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
                    beginSlotExprDrag(bestSlot, worldX, worldY, mouseX, mouseY);
                    return true;
                }
                if (bestSlot.getKind() == ParamSlot.ParamKind.ENUM_CYCLE
                        || bestSlot.getKind() == ParamSlot.ParamKind.BOOL_TOGGLE
                        || bestSlot.getKind() == ParamSlot.ParamKind.COMPACT_ACTION) {
                    pressedSlot = bestSlot;
                }
                handleParamSlotClick(bestSlot);
                return true;
            }

            // Floating expressions hit-test
            for (int e = lastLayout.floatingExprs.size() - 1; e >= 0; e--) {
                BlockLayoutEngine.FloatingExprLayout fel = lastLayout.floatingExprs.get(e);
                if (fel.exprLayout != null && fel.exprLayout.bounds.contains(worldX, worldY)) {
                    selectFloatingExpr(fel.floatingExpr);
                    beginCanvasExprDrag(fel, worldX, worldY, mouseX, mouseY);
                    return true;
                }
            }

            // Floating stacks hit-test
            for (int f = lastLayout.floatingStacks.size() - 1; f >= 0; f--) {
                BlockLayoutEngine.FloatingStackLayout fl = lastLayout.floatingStacks.get(f);
                for (int b = fl.blocks.size() - 1; b >= 0; b--) {
                    BlockLayoutEngine.BlockLayout bl = fl.blocks.get(b);
                    if (hitBlockLayout(bl, worldX, worldY)) {
                        selectBlock(null, bl);
                        beginCanvasBlockDrag(bl, worldX, worldY, mouseX, mouseY);
                        return true;
                    }
                }
            }

            // Custom definition hats & their body blocks hit-test
            for (int c = lastLayout.customDefs.size() - 1; c >= 0; c--) {
                BlockLayoutEngine.CustomDefLayout cdl = lastLayout.customDefs.get(c);
                for (int b = cdl.blocks.size() - 1; b >= 0; b--) {
                    BlockLayoutEngine.BlockLayout bl = cdl.blocks.get(b);
                    if (hitBlockLayout(bl, worldX, worldY)) {
                        selectBlock(null, bl);
                        beginCanvasBlockDrag(bl, worldX, worldY, mouseX, mouseY);
                        return true;
                    }
                }
                if (cdl.hatCapBounds.contains(worldX, worldY) || cdl.hatHeaderBounds.contains(worldX, worldY)) {
                    clearSelection();
                    selectedCustomDef = cdl.customDef;
                    dragKind = DragKind.CUSTOM_DEF_HAT;
                    dragActivated = false;
                    dragStartX = mouseX;
                    dragStartY = mouseY;
                    draggedCustomDef = cdl.customDef;
                    customDefOriginX = cdl.customDef.getX();
                    customDefOriginY = cdl.customDef.getY();
                    return true;
                }
            }

            // Thread blocks & hats hit-test
            for (int t = lastLayout.threads.size() - 1; t >= 0; t--) {
                BlockLayoutEngine.ThreadLayout tl = lastLayout.threads.get(t);
                for (int b = tl.blocks.size() - 1; b >= 0; b--) {
                    BlockLayoutEngine.BlockLayout bl = tl.blocks.get(b);
                    if (hitBlockLayout(bl, worldX, worldY)) {
                        selectBlock(tl.thread, bl);
                        beginCanvasBlockDrag(bl, worldX, worldY, mouseX, mouseY);
                        return true;
                    }
                }
                if (tl.hatCapBounds.contains(worldX, worldY) || tl.hatHeaderBounds.contains(worldX, worldY)) {
                    selectThread(tl.thread);
                    beginThreadHatDrag(tl.thread, mouseX, mouseY);
                    return true;
                }
            }
        }

        clearSelection();
        dragKind = DragKind.PAN_CANVAS;
        dragActivated = true;
        dragStartX = mouseX;
        dragStartY = mouseY;
        return true;
    }

    private static boolean hitBlockLayout(BlockLayoutEngine.BlockLayout bl, double worldX, double worldY) {
        return bl.headerBounds.contains(worldX, worldY)
                || (bl.elseBarBounds != null && bl.elseBarBounds.contains(worldX, worldY))
                || (bl.footerBounds != null && bl.footerBounds.contains(worldX, worldY));
    }

    private void beginCreateVariableInline() {
        creatingVarIsList = (activeRailTab == RailTab.LISTS);
        creatingVarActive = true;
        int listBottom = getPaletteListBottom();
        int chipH = 18;
        int chipY = Math.max(DRAWER_HEADER_HEIGHT + 6, listBottom - chipH - 4);
        creatingVarChipRect = new Rect(RAIL_WIDTH + 10, chipY, DRAWER_WIDTH - 20, chipH);

        final boolean asList = creatingVarIsList;
        clearLiveEditTarget();
        inlineEditShape = ParamSlot.SlotShape.CAPSULE;
        inlineEditor.begin(creatingVarChipRect, "", false, new InlineTextEditor.CommitCallback() {
            @Override
            public void onCommit(String newValue) {
                creatingVarActive = false;
                String trimmed = newValue == null ? "" : newValue.trim().replace(' ', '_');
                if (trimmed.isEmpty()) {
                    return;
                }
                if (document.hasVariable(trimmed)) {
                    playSound(UiSoundEvent.ERROR_BEEP);
                    setStatus("已存在: " + trimmed, 0xFFFACC15);
                    return;
                }
                undoRedo.pushSnapshot(document);
                ValueType type = asList ? ValueType.LIST : ValueType.NUMBER;
                MacroValue initVal = MacroValue.defaultFor(type);
                document.addVariable(new VariableDef(trimmed, type, initVal));
                syncPaletteWithDocument();
                revalidateDocument();
                playSound(UiSoundEvent.CREATE_ITEM);
                setStatus((asList ? "新建列表 " : "新建变量 ") + trimmed, 0xFF4ADE80);
            }
        });
    }

    private void handleRailButtonClick(RailButton rb) {
        closeDropdown();
        playSound(UiSoundEvent.BUTTON_CLICK);
        if ("settings".equals(rb.id)) {
            if (host != null) {
                host.openSettings();
            }
            return;
        }
        if ("issues".equals(rb.id)) {
            if (!lastValidationReport.isValid()) {
                ValidationIssue first = lastValidationReport.getIssues().get(0);
                openQuickFix(first, findBlockById(first.getBlockId()));
            }
            return;
        }
        if (rb.tab != null) {
            selectRailTab(rb.tab);
        }
    }

    public void selectRailTab(RailTab tab) {
        if (tab == null) {
            return;
        }
        creatingVarActive = false;
        if (tab == RailTab.SEARCH) {
            if (this.activeRailTab == RailTab.SEARCH && this.drawerOpen) {
                setDrawerOpenPreservingCanvas(false);
                searchInputFocused = false;
            } else {
                if (this.activeRailTab != RailTab.SEARCH) {
                    this.lastNonSearchTab = this.activeRailTab;
                }
                this.activeRailTab = RailTab.SEARCH;
                setDrawerOpenPreservingCanvas(true);
                searchInputFocused = true;
                refreshSearchResults();
            }
            return;
        }
        searchInputFocused = false;
        if (this.activeRailTab == tab) {
            setDrawerOpenPreservingCanvas(!this.drawerOpen);
        } else {
            this.activeRailTab = tab;
            this.lastNonSearchTab = tab;
            setDrawerOpenPreservingCanvas(true);
            if (tab.paletteCategory != null) {
                palette.setSelectedCategory(tab.paletteCategory);
            }
        }
    }

    private boolean handleMenuDrawerClick(double mouseX, double mouseY) {
        if (scriptNameRect.contains(mouseX, mouseY)) {
            playSound(UiSoundEvent.BUTTON_CLICK);
            clearLiveEditTarget();
            inlineEditShape = ParamSlot.SlotShape.RECT;
            beginInlineAtClick(scriptNameRect, document.getScriptName(), false, new InlineTextEditor.CommitCallback() {
                @Override
                public void onCommit(String newValue) {
                    String trimmed = newValue == null ? "" : newValue.trim();
                    if (!trimmed.isEmpty() && !trimmed.equals(document.getScriptName())) {
                        undoRedo.pushSnapshot(document);
                        document.setScriptName(trimmed);
                        currentFileName = trimmed + ".json";
                    }
                }
            });
            return true;
        }
        if (gridToggleRect.contains(mouseX, mouseY)) {
            pressedControlId = "grid_toggle";
            showGrid = !showGrid;
            playSound(UiSoundEvent.BUTTON_CLICK);
            return true;
        }
        if (loadListOpen) {
            for (int i = 0; i < loadScriptNames.size() && i < loadScriptRects.size(); i++) {
                if (loadScriptRects.get(i).contains(mouseX, mouseY)) {
                    playSound(UiSoundEvent.BUTTON_CLICK);
                    loadScriptByFile(loadScriptNames.get(i));
                    return true;
                }
            }
        }
        for (DrawerButton btn : menuButtons) {
            if (btn.bounds.contains(mouseX, mouseY)) {
                if (isButtonEnabled(btn.id)) {
                    pressedControlId = btn.id;
                    playSound(UiSoundEvent.BUTTON_CLICK);
                } else {
                    playSound(UiSoundEvent.ERROR_BEEP);
                }
                handleMenuAction(btn.id);
                return true;
            }
        }
        return true;
    }

    private void handleMenuAction(String id) {
        if ("save".equals(id)) {
            saveCurrentScript(true);
        } else if ("new".equals(id)) {
            undoRedo.pushSnapshot(document);
            clearSelection();
            closeQuickFix();
            cancelInlineAndVarCreation();
            String mcVer = host != null ? host.getMinecraftVersion() : "1.21.10";
            String baseName = "macro_" + (System.currentTimeMillis() % 10000);
            this.document = EditorDocument.createBlank(baseName, mcVer);
            this.currentFileName = baseName + ".json";
            viewport.reset();
            syncPaletteWithDocument();
            revalidateDocument();
            setStatus("已新建 " + currentFileName, 0xFF4ADE80);
        } else if ("load_toggle".equals(id)) {
            loadScriptNames.clear();
            if (host != null) {
                loadScriptNames.addAll(host.listScripts());
            }
            loadListOpen = !loadListOpen;
            if (loadListOpen && loadScriptNames.isEmpty()) {
                setStatus("未找到已保存脚本", 0xFFFACC15);
                loadListOpen = false;
            }
        } else if ("undo".equals(id)) {
            performUndo();
        } else if ("redo".equals(id)) {
            performRedo();
        } else if ("exit".equals(id)) {
            requestExitEditor();
        }
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (isCustomDeleteConfirmOpen() || isCustomWizardOpen() || exitConfirmDialogOpen) {
            return true;
        }
        if (suggestDraggingThumb && isSuggestPopupOpen()) {
            updateSuggestScrollFromThumbDrag(mouseY);
            return true;
        }
        if (activeDropdownDraggingThumb && isDropdownOpen()) {
            updateDropdownScrollFromThumbDrag(mouseY);
            return true;
        }
        if (isDropdownOpen()) {
            return true;
        }
        if (dragKind == DragKind.NONE) {
            return false;
        }
        if (dragKind == DragKind.PAN_CANVAS) {
            viewport.panByScreenDelta(deltaX, deltaY);
            return true;
        }
        if (dragKind == DragKind.MARQUEE_SELECT) {
            if (!dragActivated) {
                if (Math.hypot(mouseX - dragStartX, mouseY - dragStartY) < 3.0) {
                    return true;
                }
                dragActivated = true;
            }
            marqueeCurX = mouseX;
            marqueeCurY = mouseY;
            updateMarqueeSelection();
            return true;
        }
        if (!dragActivated) {
            if (Math.hypot(mouseX - dragStartX, mouseY - dragStartY) < 3.0) {
                return true;
            }
            activatePendingDrag();
        }
        if (dragKind == DragKind.MULTI_GROUP) {
            double dxWorld = (mouseX - dragStartX) / viewport.getZoom();
            double dyWorld = (mouseY - dragStartY) / viewport.getZoom();
            for (GroupThreadItem item : groupDragThreads) {
                item.thread.setX(item.originX + dxWorld);
                item.thread.setY(item.originY + dyWorld);
            }
            for (GroupStackItem item : groupDragStacks) {
                item.stack.setX(item.originX + dxWorld);
                item.stack.setY(item.originY + dyWorld);
            }
            for (GroupExprItem item : groupDragExprs) {
                item.floatingExpr.setX(item.originX + dxWorld);
                item.floatingExpr.setY(item.originY + dyWorld);
            }
            if (isSingleStackGroupDrag()) {
                updateActiveSnapTargetForSoloGroup(mouseX, mouseY);
            }
            return true;
        }
        if (dragKind == DragKind.THREAD_HAT && draggedThread != null) {
            double dxWorld = (mouseX - dragStartX) / viewport.getZoom();
            double dyWorld = (mouseY - dragStartY) / viewport.getZoom();
            draggedThread.setX(threadOriginX + dxWorld);
            draggedThread.setY(threadOriginY + dyWorld);
            updateEmptyHatAttachTarget(mouseX, mouseY);
            return true;
        }
        if (dragKind == DragKind.CUSTOM_DEF_HAT && draggedCustomDef != null) {
            double dxWorld = (mouseX - dragStartX) / viewport.getZoom();
            double dyWorld = (mouseY - dragStartY) / viewport.getZoom();
            draggedCustomDef.setX(customDefOriginX + dxWorld);
            draggedCustomDef.setY(customDefOriginY + dyWorld);
            return true;
        }
        if (dragActivated
                && (dragKind == DragKind.PALETTE_THREAD || dragKind == DragKind.PALETTE_BLOCK || dragKind == DragKind.PALETTE_EXPR)
                && drawerOpen
                && !drawerAutoCollapsedByDrag
                && mouseX >= getCanvasLeft()) {
            setDrawerOpenPreservingCanvas(false);
            drawerAutoCollapsedByDrag = true;
        }
        if (dragKind == DragKind.PALETTE_THREAD) {
            updateEmptyHatAttachTarget(mouseX, mouseY);
            return true;
        }
        updateActiveSnapTarget(mouseX, mouseY);
        return true;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (isCustomDeleteConfirmOpen()) {
            return true;
        }
        pressedControlId = null;
        pressedSlot = null;
        if (suggestDraggingThumb) {
            suggestDraggingThumb = false;
            return true;
        }
        if (activeDropdownDraggingThumb) {
            activeDropdownDraggingThumb = false;
            return true;
        }
        if (dragKind == DragKind.NONE) {
            return false;
        }
        if (dragActivated) {
            finishActiveDrag(mouseX, mouseY);
        } else if (dragKind == DragKind.MULTI_GROUP) {
            // Clicked an already-selected item without dragging -> collapse to single selection
            if (pendingCollapseBlock != null && pendingCollapseBlockLayout != null) {
                selectBlock(pendingCollapseThread, pendingCollapseBlockLayout);
            } else if (pendingCollapseExpr != null) {
                selectFloatingExpr(pendingCollapseExpr);
            } else if (pendingCollapseThread != null) {
                selectThread(pendingCollapseThread);
            }
        } else if (dragKind == DragKind.MARQUEE_SELECT && !ctrlHeld) {
            clearSelection();
        } else if (dragKind == DragKind.SLOT_EXPR && pendingExprSlot != null) {
            handleParamSlotClick(pendingExprSlot);
        } else if (dragKind == DragKind.CANVAS_EXPR && draggedFloatingExpr != null && draggedExpr != null) {
            handleFloatingExprClick(draggedFloatingExpr, draggedExpr);
        }
        clearDragState();
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (isCustomDeleteConfirmOpen() || exitConfirmDialogOpen) {
            return true;
        }
        if (isSuggestPopupOpen()) {
            int maxScroll = Math.max(0, activeSuggestions.size() - DROPDOWN_MAX_VISIBLE_ROWS);
            if (maxScroll > 0 && suggestMenuRect.contains(mouseX, mouseY)) {
                int step = scrollY > 0 ? -1 : 1;
                activeSuggestScroll = Math.max(0, Math.min(maxScroll, activeSuggestScroll + step));
                return true;
            }
        }
        if (isDropdownOpen()) {
            int maxScroll = Math.max(0, activeDropdownOptions.size() - DROPDOWN_MAX_VISIBLE_ROWS);
            if (maxScroll > 0 && dropdownMenuRect.contains(mouseX, mouseY)) {
                int step = scrollY > 0 ? -1 : 1;
                activeDropdownScroll = Math.max(0, Math.min(maxScroll, activeDropdownScroll + step));
            }
            return true;
        }
        int canvasX = getCanvasLeft();
        if (drawerOpen && mouseX >= RAIL_WIDTH && mouseX < canvasX) {
            if (activeRailTab == RailTab.MENU) {
                int delta = scrollY > 0 ? -24 : 24;
                menuScrollOffset = Math.max(0, Math.min(240, menuScrollOffset + delta));
                return true;
            }
            int listTop = activeRailTab == RailTab.SEARCH ? (DRAWER_HEADER_HEIGHT + 34) : (DRAWER_HEADER_HEIGHT + 4);
            int visibleH = Math.max(1, getPaletteListBottom() - listTop);
            int delta = scrollY > 0 ? -PALETTE_SCROLL_STEP : PALETTE_SCROLL_STEP;
            palette.scrollByContentHeight(delta, visibleH, totalPaletteContentHeight);
            return true;
        }
        if (mouseX >= canvasX) {
            viewport.zoomAtScreenPoint(mouseX, mouseY, canvasX, 0, scrollY);
            return true;
        }
        return false;
    }

    public boolean keyPressed(int keyCode, int modifiers) {
        if (isCustomDeleteConfirmOpen()) {
            return handleCustomDeleteConfirmKeyPressed(keyCode);
        }
        if (isCustomWizardOpen()) {
            return handleCustomWizardKeyPressed(keyCode);
        }
        if (exitConfirmDialogOpen) {
            if (keyCode == UiKeyCodes.KEY_ESCAPE) {
                exitConfirmDialogOpen = false;
                playSound(UiSoundEvent.BUTTON_CLICK);
            }
            return true;
        }
        if (isDropdownOpen()) {
            return handleDropdownKeyPressed(keyCode);
        }
        if (isKeyCaptureActive()) {
            String token = UiKeyCodes.keyCodeToToken(keyCode);
            keyCaptureHeldTokens.add(token);
            keyCaptureChordTokens.add(token);
            return true;
        }
        altHeld = (modifiers & UiKeyCodes.MOD_ALT) != 0
                || keyCode == UiKeyCodes.KEY_LEFT_ALT
                || keyCode == UiKeyCodes.KEY_RIGHT_ALT;
        if (keyCode == UiKeyCodes.KEY_LEFT_CONTROL || keyCode == UiKeyCodes.KEY_RIGHT_CONTROL) {
            ctrlHeld = true;
        }
        if (inlineEditor.isActive()) {
            if (isSuggestPopupOpen()) {
                int total = activeSuggestions.size();
                if (keyCode == UiKeyCodes.KEY_UP) {
                    activeSuggestHighlight = activeSuggestHighlight <= 0 ? (total - 1) : (activeSuggestHighlight - 1);
                    suggestUserNavigated = true;
                    ensureSuggestHighlightVisible();
                    return true;
                }
                if (keyCode == UiKeyCodes.KEY_DOWN) {
                    activeSuggestHighlight = (activeSuggestHighlight + 1) % total;
                    suggestUserNavigated = true;
                    ensureSuggestHighlightVisible();
                    return true;
                }
                if (keyCode == UiKeyCodes.KEY_TAB) {
                    commitSuggestionAt(activeSuggestHighlight);
                    return true;
                }
                if (keyCode == UiKeyCodes.KEY_ENTER || keyCode == UiKeyCodes.KEY_KP_ENTER) {
                    if (activeSuggestCategory == GameIdCategory.COMMAND) {
                        if (suggestUserNavigated) {
                            commitSuggestionAt(activeSuggestHighlight);
                            return true;
                        }
                    } else if (suggestUserNavigated || containsNonAscii(inlineEditor.getText())) {
                        commitSuggestionAt(activeSuggestHighlight);
                        return true;
                    }
                }
            }
            boolean handled = inlineEditor.handleKeyPressed(keyCode);
            if (inlineEditor.isActive() && keyCode == UiKeyCodes.KEY_ENTER && inlineEditor.isInvalidInput()) {
                playSound(UiSoundEvent.ERROR_BEEP);
            }
            if (!inlineEditor.isActive()) {
                clearSuggestPopup();
                creatingVarActive = false;
                clearLiveEditTarget();
            } else {
                refreshSuggestions();
            }
            return handled;
        }
        if (keyCode == UiKeyCodes.KEY_ESCAPE && activeVarDialogName != null) {
            activeVarDialogName = null;
            playSound(UiSoundEvent.BUTTON_CLICK);
            return true;
        }
        if (activeRailTab == RailTab.SEARCH && drawerOpen && searchInputFocused) {
            boolean ctrlSearch = (modifiers & UiKeyCodes.MOD_CONTROL) != 0;
            if (keyCode == UiKeyCodes.KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    refreshSearchResults();
                }
                return true;
            }
            if (keyCode == UiKeyCodes.KEY_ESCAPE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = "";
                    refreshSearchResults();
                } else {
                    searchInputFocused = false;
                    selectRailTab(lastNonSearchTab != null ? lastNonSearchTab : RailTab.FLOW);
                }
                playSound(UiSoundEvent.BUTTON_CLICK);
                return true;
            }
            if (ctrlSearch && keyCode == UiKeyCodes.KEY_F) {
                return true;
            }
            if (ctrlSearch && keyCode == UiKeyCodes.KEY_S) {
                saveCurrentScript(true);
                return true;
            }
            if (keyCode == UiKeyCodes.KEY_ENTER || keyCode == UiKeyCodes.KEY_KP_ENTER) {
                searchInputFocused = false;
                return true;
            }
            return true;
        }
        boolean ctrl = (modifiers & UiKeyCodes.MOD_CONTROL) != 0;
        if (ctrl && keyCode == UiKeyCodes.KEY_F) {
            if (activeRailTab != RailTab.SEARCH) {
                lastNonSearchTab = activeRailTab;
            }
            activeRailTab = RailTab.SEARCH;
            setDrawerOpenPreservingCanvas(true);
            searchInputFocused = true;
            refreshSearchResults();
            playSound(UiSoundEvent.BUTTON_CLICK);
            return true;
        }
        if (ctrl && keyCode == UiKeyCodes.KEY_Z) {
            performUndo();
            return true;
        }
        if (ctrl && keyCode == UiKeyCodes.KEY_Y) {
            performRedo();
            return true;
        }
        if (ctrl && keyCode == UiKeyCodes.KEY_D) {
            duplicateSelectedSingle();
            return true;
        }
        if (ctrl && keyCode == UiKeyCodes.KEY_S) {
            saveCurrentScript(true);
            return true;
        }
        if (keyCode == UiKeyCodes.KEY_DELETE || keyCode == UiKeyCodes.KEY_BACKSPACE) {
            if (deleteCurrentSelection()) {
                return true;
            }
        }
        if (keyCode == UiKeyCodes.KEY_ESCAPE) {
            if (activeQuickFixIssue != null) {
                closeQuickFix();
                return true;
            }
            requestExitEditor();
            return true;
        }
        return false;
    }

    public boolean keyReleased(int keyCode, int modifiers) {
        if (isKeyCaptureActive()) {
            String token = UiKeyCodes.keyCodeToToken(keyCode);
            keyCaptureHeldTokens.remove(token);
            if (!keyCaptureChordTokens.isEmpty()) {
                String combo = UiKeyCodes.normalizeCombo(keyCaptureChordTokens);
                ParamSlot slot = findActiveKeyCaptureSlot();
                if (slot != null && !combo.isEmpty()) {
                    String prev = slot.getTextValue();
                    if (!combo.equals(prev)) {
                        undoRedo.pushSnapshot(document);
                        slot.setTextValue(combo);
                        revalidateDocument();
                    }
                    playSound(UiSoundEvent.BUTTON_CLICK);
                }
                cancelKeyCapture();
            }
            return true;
        }
        if (keyCode == UiKeyCodes.KEY_LEFT_ALT || keyCode == UiKeyCodes.KEY_RIGHT_ALT) {
            altHeld = false;
            return true;
        }
        if (keyCode == UiKeyCodes.KEY_LEFT_CONTROL || keyCode == UiKeyCodes.KEY_RIGHT_CONTROL) {
            ctrlHeld = false;
            return true;
        }
        altHeld = (modifiers & UiKeyCodes.MOD_ALT) != 0;
        ctrlHeld = (modifiers & UiKeyCodes.MOD_CONTROL) != 0;
        return false;
    }

    public boolean charTyped(char ch) {
        if (isCustomDeleteConfirmOpen()) {
            return true;
        }
        if (isCustomWizardOpen()) {
            return handleCustomWizardCharTyped(ch);
        }
        if (exitConfirmDialogOpen) {
            return true;
        }
        if (inlineEditor.isActive()) {
            boolean handled = inlineEditor.handleCharTyped(ch);
            if (handled) {
                refreshSuggestions();
            }
            return handled;
        }
        if (activeRailTab == RailTab.SEARCH && drawerOpen && searchInputFocused) {
            if (ch >= 32 && ch != 127) {
                searchQuery = searchQuery + ch;
                refreshSearchResults();
                return true;
            }
        }
        return false;
    }

    public void fitCanvasToContent() {
        int canvasW = Math.max(1, screenWidth - getCanvasLeft());
        if (lastLayout == null) {
            viewport.reset();
            return;
        }
        Rect bounds = lastLayout.getContentBounds();
        if (bounds == null) {
            viewport.reset();
            return;
        }
        viewport.fitBounds(bounds.x, bounds.y, bounds.right(), bounds.bottom(), canvasW, screenHeight);
        setStatus("适应画面", 0xFF38BDF8);
    }

    public void applyQuickReplace(
            ValidationIssue issue,
            EditorBlock targetBlock,
            String replacement,
            boolean replaceAll
    ) {
        if (issue == null || replacement == null || replacement.isEmpty()) {
            return;
        }
        undoRedo.pushSnapshot(document);
        if (replaceAll) {
            String invalid = issue.getInvalidValue();
            for (EditorThread t : document.getThreads()) {
                replaceInBlocks(t.getBody(), issue.getKind(), invalid, replacement);
            }
        } else if (targetBlock != null) {
            replaceInBlock(targetBlock, issue.getKind(), issue.getInvalidValue(), replacement);
        }
        revalidateDocument();
        setStatus("已修复 -> " + replacement, 0xFF4ADE80);
    }

    private static void replaceInBlocks(
            List<EditorBlock> blocks,
            ValidationIssue.IssueKind kind,
            String invalidValue,
            String replacement
    ) {
        for (EditorBlock b : blocks) {
            replaceInBlock(b, kind, invalidValue, replacement);
            replaceInBlocks(b.getDoBlocks(), kind, invalidValue, replacement);
            replaceInBlocks(b.getElseBlocks(), kind, invalidValue, replacement);
        }
    }

    private static void replaceInBlock(
            EditorBlock block,
            ValidationIssue.IssueKind kind,
            String invalidValue,
            String replacement
    ) {
        if (kind == ValidationIssue.IssueKind.UNKNOWN_CUSTOM_BLOCK) {
            if (block.getOp() == BlockOp.CALL_CUSTOM && invalidValue.equals(block.getCustomBlockName())) {
                block.setCustomBlockName(replacement);
            }
            return;
        }
        replaceInExpr(block.getCondition(), invalidValue, replacement);
        replaceInExpr(block.getCountExpr(), invalidValue, replacement);
        replaceInExpr(block.getFromExpr(), invalidValue, replacement);
        replaceInExpr(block.getToExpr(), invalidValue, replacement);
        replaceInExpr(block.getStepExpr(), invalidValue, replacement);
        replaceInExpr(block.getTicksExpr(), invalidValue, replacement);
        replaceInExpr(block.getValueExpr(), invalidValue, replacement);
        replaceInExpr(block.getIndexExpr(), invalidValue, replacement);
        replaceInExpr(block.getItemIdExpr(), invalidValue, replacement);
        replaceInExpr(block.getSlotExpr(), invalidValue, replacement);
        replaceInExpr(block.getYawExpr(), invalidValue, replacement);
        replaceInExpr(block.getPitchExpr(), invalidValue, replacement);
        replaceInExpr(block.getDurationTicksExpr(), invalidValue, replacement);
        replaceInExpr(block.getTargetPosExpr(), invalidValue, replacement);
        replaceInExpr(block.getToSlotExpr(), invalidValue, replacement);
        replaceInExpr(block.getRangeExpr(), invalidValue, replacement);
        replaceInExpr(block.getVolumeExpr(), invalidValue, replacement);
        for (EditorExpr arg : block.getArgs()) {
            replaceInExpr(arg, invalidValue, replacement);
        }
    }

    private static void replaceInExpr(EditorExpr expr, String invalidValue, String replacement) {
        if (expr == null) {
            return;
        }
        if (expr.getOp() == ExprOp.CONST_STRING && invalidValue.equals(expr.getStringValue())) {
            expr.setStringValue(replacement);
        }
        replaceInExpr(expr.getLeft(), invalidValue, replacement);
        replaceInExpr(expr.getRight(), invalidValue, replacement);
        replaceInExpr(expr.getXExpr(), invalidValue, replacement);
        replaceInExpr(expr.getYExpr(), invalidValue, replacement);
        replaceInExpr(expr.getZExpr(), invalidValue, replacement);
        replaceInExpr(expr.getIndexExpr(), invalidValue, replacement);
        replaceInExpr(expr.getItemIdExpr(), invalidValue, replacement);
        replaceInExpr(expr.getMaxDistanceExpr(), invalidValue, replacement);
        for (EditorExpr p : expr.getParts()) {
            replaceInExpr(p, invalidValue, replacement);
        }
    }

    public void revalidateDocument() {
        if (host == null || document == null) {
            lastValidationReport = PreflightReport.empty();
            return;
        }
        lastValidationReport = host.validateScript(document.toScriptIr());
    }

    private Map<String, CustomBlockDef> buildCustomDefLookup() {
        Map<String, CustomBlockDef> map = new java.util.LinkedHashMap<String, CustomBlockDef>();
        if (document != null) {
            for (CustomBlockDef def : document.getCustomBlocks()) {
                map.put(def.getName(), def);
            }
            for (EditorCustomDef ed : document.getCustomDefs()) {
                map.put(ed.getName(), ed.toCustomBlockDef());
            }
        }
        return map;
    }

    public void refreshCustomPalette() {
        Map<String, CustomBlockDef> map = new java.util.LinkedHashMap<String, CustomBlockDef>();
        if (document != null) {
            for (CustomBlockDef def : document.getCustomBlocks()) {
                map.put(def.getName(), def);
            }
            for (EditorCustomDef ed : document.getCustomDefs()) {
                map.put(ed.getName(), ed.toCustomBlockDef());
            }
        }
        palette.setCustomBlocks(new ArrayList<CustomBlockDef>(map.values()));
    }

    private void handleParamSlotClick(final ParamSlot slot) {
        if (slot.getKind() == ParamSlot.ParamKind.KEY_CAPTURE) {
            if (isKeyCaptureActive() && matchesActiveKeyCapture(slot)) {
                cancelKeyCapture();
            } else {
                beginKeyCapture(slot);
            }
            playSound(UiSoundEvent.BUTTON_CLICK);
            return;
        }
        if (slot.getKind() == ParamSlot.ParamKind.DROPDOWN) {
            if (isDropdownOpen() && matchesActiveDropdown(slot)) {
                closeDropdown();
            } else {
                openDropdown(slot);
            }
            playSound(UiSoundEvent.BUTTON_CLICK);
            return;
        }
        if (slot.getKind() == ParamSlot.ParamKind.ENUM_CYCLE
                || slot.getKind() == ParamSlot.ParamKind.BOOL_TOGGLE
                || slot.getKind() == ParamSlot.ParamKind.COMPACT_ACTION) {
            undoRedo.pushSnapshot(document);
            slot.triggerCycleOrToggle();
            playSound(UiSoundEvent.BUTTON_CLICK);
            revalidateDocument();
            return;
        }

        if (slot.getKind() == ParamSlot.ParamKind.TEXT
                || slot.getKind() == ParamSlot.ParamKind.NUMBER
                || slot.getKind() == ParamSlot.ParamKind.VAR_SLOT
                || slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
            playSound(UiSoundEvent.BUTTON_CLICK);
            Rect screenRect = worldToScreenRect(slot.getBounds());
            boolean numeric = slot.getKind() == ParamSlot.ParamKind.NUMBER;
            setLiveEditSlot(slot);
            inlineEditShape = ParamSlot.SlotShape.CAPSULE;
            beginInlineAtClick(screenRect, slot.getTextValue(), numeric, new InlineTextEditor.CommitCallback() {
                @Override
                public void onCommit(String newValue) {
                    clearLiveEditTarget();
                    String val = newValue == null ? "" : newValue;
                    if (slot.getKind() == ParamSlot.ParamKind.VAR_SLOT
                            || slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
                        val = val.trim().replace(' ', '_');
                        if (slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE && val.isEmpty()) {
                            val = "i";
                        }
                    }
                    undoRedo.pushSnapshot(document);
                    slot.setTextValue(val);
                    revalidateDocument();
                }
            });
            return;
        }

        if (slot.getKind() == ParamSlot.ParamKind.EXPR_SLOT) {
            final EditorExpr expr = slot.getExprValue();
            final GameIdCategory suggestCat = slot.getGameIdCategory();
            if (expr == null) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                Rect screenRect = worldToScreenRect(slot.getBounds());
                boolean boolSlot = slot.getSlotShape() == ParamSlot.SlotShape.DIAMOND;
                if (boolSlot) {
                    undoRedo.pushSnapshot(document);
                    slot.setExprValue(EditorExpr.bool(true));
                    revalidateDocument();
                } else if (suggestCat != GameIdCategory.NONE) {
                    setLiveEditSlot(slot);
                    inlineEditShape = ParamSlot.SlotShape.CAPSULE;
                    beginInlineAtClick(screenRect, "", false, new InlineTextEditor.CommitCallback() {
                        @Override
                        public void onCommit(String newValue) {
                            clearSuggestPopup();
                            clearLiveEditTarget();
                            undoRedo.pushSnapshot(document);
                            slot.setExprValue(EditorExpr.string(newValue == null ? "" : newValue));
                            revalidateDocument();
                        }
                    });
                    activeSuggestCategory = suggestCat;
                    refreshSuggestions();
                } else if (slot.getParentExpr() != null && slot.getParentExpr().getOp() == ExprOp.CONCAT) {
                    setLiveEditSlot(slot);
                    inlineEditShape = ParamSlot.SlotShape.CAPSULE;
                    beginInlineAtClick(screenRect, "", false, new InlineTextEditor.CommitCallback() {
                        @Override
                        public void onCommit(String newValue) {
                            clearLiveEditTarget();
                            undoRedo.pushSnapshot(document);
                            slot.setExprValue(EditorExpr.string(newValue == null ? "" : newValue));
                            revalidateDocument();
                        }
                    });
                } else {
                    setLiveEditSlot(slot);
                    inlineEditShape = ParamSlot.SlotShape.CAPSULE;
                    beginInlineAtClick(screenRect, "0", true, new InlineTextEditor.CommitCallback() {
                        @Override
                        public void onCommit(String newValue) {
                            clearLiveEditTarget();
                            try {
                                double parsed = Double.parseDouble(newValue.trim());
                                undoRedo.pushSnapshot(document);
                                slot.setExprValue(EditorExpr.number(parsed));
                                revalidateDocument();
                            } catch (NumberFormatException ignored) {
                                undoRedo.pushSnapshot(document);
                                slot.setExprValue(EditorExpr.string(newValue == null ? "" : newValue));
                                revalidateDocument();
                            }
                        }
                    });
                }
                return;
            }
            if (expr.getOp() == ExprOp.CONST_BOOL) {
                undoRedo.pushSnapshot(document);
                expr.setBooleanValue(!expr.isBooleanValue());
                playSound(UiSoundEvent.BUTTON_CLICK);
                revalidateDocument();
                return;
            }
            if (expr.getOp() == ExprOp.CONST_NUMBER) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                Rect screenRect = worldToScreenRect(slot.getBounds());
                setLiveEditExpr(expr);
                inlineEditShape = ParamSlot.SlotShape.CAPSULE;
                beginInlineAtClick(screenRect, expr.toDisplayLabel(), true, new InlineTextEditor.CommitCallback() {
                    @Override
                    public void onCommit(String newValue) {
                        clearLiveEditTarget();
                        try {
                            double parsed = Double.parseDouble(newValue.trim());
                            undoRedo.pushSnapshot(document);
                            expr.setNumberValue(parsed);
                            revalidateDocument();
                        } catch (NumberFormatException ignored) {
                            playSound(UiSoundEvent.ERROR_BEEP);
                            setStatus("无效数字: " + newValue, 0xFFF87171);
                        }
                    }
                });
                return;
            }
            if (expr.getOp() == ExprOp.CONST_STRING) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                Rect screenRect = worldToScreenRect(slot.getBounds());
                setLiveEditExpr(expr);
                inlineEditShape = ParamSlot.SlotShape.CAPSULE;
                beginInlineAtClick(screenRect, expr.getStringValue(), false, new InlineTextEditor.CommitCallback() {
                    @Override
                    public void onCommit(String newValue) {
                        clearSuggestPopup();
                        clearLiveEditTarget();
                        undoRedo.pushSnapshot(document);
                        expr.setStringValue(newValue == null ? "" : newValue);
                        revalidateDocument();
                    }
                });
                if (suggestCat != GameIdCategory.NONE) {
                    activeSuggestCategory = suggestCat;
                    refreshSuggestions();
                }
                return;
            }
            if (expr.getOp() == ExprOp.GET_VAR) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                Rect screenRect = worldToScreenRect(slot.getBounds());
                setLiveEditExpr(expr);
                inlineEditShape = ParamSlot.SlotShape.CAPSULE;
                beginInlineAtClick(screenRect, expr.getName(), false, new InlineTextEditor.CommitCallback() {
                    @Override
                    public void onCommit(String newValue) {
                        clearLiveEditTarget();
                        if (newValue != null && !newValue.trim().isEmpty()) {
                            undoRedo.pushSnapshot(document);
                            expr.setName(newValue.trim());
                            revalidateDocument();
                        }
                    }
                });
            }
        }
    }

    private void handleFloatingExprClick(final FloatingExpr floatingExpr, final EditorExpr expr) {
        if (lastLayout == null) {
            return;
        }
        Rect bounds = null;
        for (BlockLayoutEngine.FloatingExprLayout fel : lastLayout.floatingExprs) {
            if (fel.floatingExpr == floatingExpr && fel.exprLayout != null) {
                bounds = fel.exprLayout.bounds;
                break;
            }
        }
        if (bounds == null) {
            return;
        }
        if (expr.getOp() == ExprOp.CONST_BOOL) {
            undoRedo.pushSnapshot(document);
            expr.setBooleanValue(!expr.isBooleanValue());
            playSound(UiSoundEvent.BUTTON_CLICK);
            revalidateDocument();
        } else if (expr.getOp() == ExprOp.CONST_NUMBER) {
            playSound(UiSoundEvent.BUTTON_CLICK);
            setLiveEditExpr(expr);
            inlineEditShape = ParamSlot.SlotShape.CAPSULE;
            beginInlineAtClick(worldToScreenRect(bounds), expr.toDisplayLabel(), true, new InlineTextEditor.CommitCallback() {
                @Override
                public void onCommit(String newValue) {
                    clearLiveEditTarget();
                    try {
                        double parsed = Double.parseDouble(newValue.trim());
                        undoRedo.pushSnapshot(document);
                        expr.setNumberValue(parsed);
                        revalidateDocument();
                    } catch (NumberFormatException ignored) {
                        playSound(UiSoundEvent.ERROR_BEEP);
                        setStatus("无效数字: " + newValue, 0xFFF87171);
                    }
                }
            });
        } else if (expr.getOp() == ExprOp.CONST_STRING) {
            playSound(UiSoundEvent.BUTTON_CLICK);
            setLiveEditExpr(expr);
            inlineEditShape = ParamSlot.SlotShape.CAPSULE;
            beginInlineAtClick(worldToScreenRect(bounds), expr.getStringValue(), false, new InlineTextEditor.CommitCallback() {
                @Override
                public void onCommit(String newValue) {
                    clearLiveEditTarget();
                    undoRedo.pushSnapshot(document);
                    expr.setStringValue(newValue == null ? "" : newValue);
                    revalidateDocument();
                }
            });
        } else if (expr.getOp() == ExprOp.GET_VAR) {
            playSound(UiSoundEvent.BUTTON_CLICK);
            setLiveEditExpr(expr);
            inlineEditShape = ParamSlot.SlotShape.CAPSULE;
            beginInlineAtClick(worldToScreenRect(bounds), expr.getName(), false, new InlineTextEditor.CommitCallback() {
                @Override
                public void onCommit(String newValue) {
                    clearLiveEditTarget();
                    if (newValue != null && !newValue.trim().isEmpty()) {
                        undoRedo.pushSnapshot(document);
                        expr.setName(newValue.trim());
                        revalidateDocument();
                    }
                }
            });
        }
    }

    private boolean isPaletteEntryLocked(ToolboxPalette.PaletteEntry entry) {
        return entry != null && entry.isRequiresBaritone() && (host == null || !host.isBaritoneAvailable());
    }

    private void beginPaletteDrag(PaletteButton pb, double mouseX, double mouseY) {
        closeDropdown();
        if (isPaletteEntryLocked(pb.entry)) {
            this.dragKind = DragKind.NONE;
            playSound(UiSoundEvent.ERROR_BEEP);
            setStatus("需安装 Baritone 模组", 0xFFFACC15);
            return;
        }
        ToolboxPalette.PaletteEntry entry = pb.entry;
        this.dragStartX = mouseX;
        this.dragStartY = mouseY;
        this.dragActivated = false;
        this.dragGrabOffsetX = Math.max(0.0, Math.min(28.0, (mouseX - pb.bounds.x) / pb.previewScale));
        this.dragGrabOffsetY = Math.max(0.0, Math.min(14.0, (mouseY - pb.bounds.y) / pb.previewScale));
        this.dragPreviewLabel = entry.getLabel();
        this.dragPreviewColor = entry.getColor();
        this.draggedBlockChain.clear();
        switch (entry.getKind()) {
            case THREAD_HAT:
                this.dragKind = DragKind.PALETTE_THREAD;
                this.draggedThread = entry.instantiateThread(0.0, 0.0);
                break;
            case BLOCK:
                this.dragKind = DragKind.PALETTE_BLOCK;
                this.draggedBlock = entry.instantiateBlock();
                this.draggedBlockChain.add(this.draggedBlock);
                break;
            case EXPR:
                this.dragKind = DragKind.PALETTE_EXPR;
                this.draggedExpr = entry.instantiateExpr();
                break;
            default:
                this.dragKind = DragKind.NONE;
                break;
        }
    }

    private void beginCanvasBlockDrag(BlockLayoutEngine.BlockLayout bl, double worldX, double worldY, double mouseX, double mouseY) {
        this.dragKind = DragKind.CANVAS_BLOCK;
        this.dragActivated = false;
        this.dragStartX = mouseX;
        this.dragStartY = mouseY;
        this.dragGrabOffsetX = Math.max(0.0, worldX - bl.headerBounds.x);
        this.dragGrabOffsetY = Math.max(0.0, Math.min(bl.headerBounds.h, worldY - bl.headerBounds.y));
        this.draggedBlock = bl.block;
        this.draggedBlockChain.clear();
        this.draggedBlockChain.add(bl.block);
        this.blockOriginList = bl.parentList;
        this.blockOriginIndex = bl.indexInParent;
        this.dragPreviewLabel = bl.block.getOp().name();
        this.dragPreviewColor = bl.block.getCategoryColor();
    }

    private void beginSlotExprDrag(ParamSlot slot, double worldX, double worldY, double mouseX, double mouseY) {
        Rect sr = slot.getBounds();
        this.dragKind = DragKind.SLOT_EXPR;
        this.dragActivated = false;
        this.dragStartX = mouseX;
        this.dragStartY = mouseY;
        this.dragGrabOffsetX = Math.max(0.0, worldX - sr.x);
        this.dragGrabOffsetY = Math.max(0.0, worldY - sr.y);
        this.pendingExprSlot = slot;
        if (slot.getKind() == ParamSlot.ParamKind.VAR_SLOT || slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
            String varName = slot.getTextValue() == null ? "" : slot.getTextValue().trim();
            if (slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE && varName.isEmpty()) {
                varName = "i";
            }
            this.draggedExpr = varName.isEmpty() ? null : EditorExpr.getVar(varName);
            if (this.draggedExpr != null && slot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
                this.draggedExpr.setLocalLoopVar(true);
            }
        } else {
            this.draggedExpr = slot.getExprValue();
        }
        this.dragPreviewLabel = draggedExpr != null ? draggedExpr.toDisplayLabel() : "Expr";
        this.dragPreviewColor = draggedExpr != null ? draggedExpr.getCategoryColor() : 0xFF1B8EA3;
    }

    private void beginCanvasExprDrag(BlockLayoutEngine.FloatingExprLayout fel, double worldX, double worldY, double mouseX, double mouseY) {
        this.dragKind = DragKind.CANVAS_EXPR;
        this.dragActivated = false;
        this.dragStartX = mouseX;
        this.dragStartY = mouseY;
        this.dragGrabOffsetX = Math.max(0.0, worldX - fel.exprLayout.bounds.x);
        this.dragGrabOffsetY = Math.max(0.0, worldY - fel.exprLayout.bounds.y);
        this.draggedFloatingExpr = fel.floatingExpr;
        this.draggedExpr = fel.floatingExpr.getExpr();
        this.dragPreviewLabel = draggedExpr != null ? draggedExpr.toDisplayLabel() : "Expr";
        this.dragPreviewColor = draggedExpr != null ? draggedExpr.getCategoryColor() : 0xFF1B8EA3;
    }

    private void beginThreadHatDrag(EditorThread thread, double mouseX, double mouseY) {
        this.dragKind = DragKind.THREAD_HAT;
        this.dragActivated = false;
        this.dragStartX = mouseX;
        this.dragStartY = mouseY;
        this.dragGrabOffsetX = 0.0;
        this.dragGrabOffsetY = 0.0;
        this.draggedThread = thread;
        this.threadOriginX = thread.getX();
        this.threadOriginY = thread.getY();
        this.dragPreviewLabel = thread.getName();
        this.dragPreviewColor = 0xFFD97706;
    }

    private void activatePendingDrag() {
        this.dragActivated = true;
        playSound(UiSoundEvent.PICKUP_BLOCK);
        if (dragKind == DragKind.THREAD_HAT) {
            undoRedo.pushSnapshot(document);
        } else if (dragKind == DragKind.CUSTOM_DEF_HAT) {
            undoRedo.pushSnapshot(document);
        } else if (dragKind == DragKind.MULTI_GROUP) {
            activateMultiGroupDrag();
            return;
        } else if (dragKind == DragKind.CANVAS_BLOCK && blockOriginList != null
                && blockOriginIndex >= 0 && blockOriginIndex < blockOriginList.size()) {
            undoRedo.pushSnapshot(document);
            draggedBlockChain.clear();
            if (altHeld) {
                draggedBlockChain.add(blockOriginList.remove(blockOriginIndex));
            } else {
                while (blockOriginIndex < blockOriginList.size()) {
                    draggedBlockChain.add(blockOriginList.remove(blockOriginIndex));
                }
            }
            draggedBlock = draggedBlockChain.isEmpty() ? null : draggedBlockChain.get(0);
        } else if (dragKind == DragKind.CANVAS_EXPR && draggedFloatingExpr != null) {
            undoRedo.pushSnapshot(document);
            document.getFloatingExprs().remove(draggedFloatingExpr);
        } else if (dragKind == DragKind.SLOT_EXPR && pendingExprSlot != null) {
            if (pendingExprSlot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE) {
                // Local loop var copies out without emptying the for header source pill
            } else if (pendingExprSlot.getKind() == ParamSlot.ParamKind.VAR_SLOT) {
                undoRedo.pushSnapshot(document);
                pendingExprSlot.setTextValue("");
            } else {
                undoRedo.pushSnapshot(document);
                pendingExprSlot.setExprValue(null);
            }
        }
        dragBaseStatementSnaps.clear();
        if (dragKind == DragKind.CANVAS_BLOCK || dragKind == DragKind.PALETTE_BLOCK) {
            if (lastRenderContext != null) {
                BlockLayoutEngine.LayoutSnapshot baseLayout = layoutEngine.compute(document, lastRenderContext, null, null);
                dragBaseStatementSnaps.addAll(baseLayout.statementSnapTargets);
            } else if (lastLayout != null) {
                dragBaseStatementSnaps.addAll(lastLayout.statementSnapTargets);
            }
        }
    }

    private static boolean canInsertChainAt(List<EditorBlock> chain, List<EditorBlock> targetList, int insertIndex) {
        if (chain == null || chain.isEmpty() || targetList == null) {
            return false;
        }
        int idx = Math.max(0, Math.min(targetList.size(), insertIndex));
        EditorBlock first = chain.get(0);
        EditorBlock last = chain.get(chain.size() - 1);
        BlockOp prevOp = idx > 0 ? targetList.get(idx - 1).getOp() : null;
        BlockOp nextOp = idx < targetList.size() ? targetList.get(idx).getOp() : null;

        if (first.getOp() == BlockOp.ELSE_IF) {
            if (prevOp != BlockOp.IF && prevOp != BlockOp.ELSE_IF) {
                return false;
            }
            if (last.getOp() == BlockOp.ELSE && (nextOp == BlockOp.ELSE_IF || nextOp == BlockOp.ELSE)) {
                return false;
            }
            return true;
        }
        if (first.getOp() == BlockOp.ELSE) {
            if (prevOp != BlockOp.IF && prevOp != BlockOp.ELSE_IF) {
                return false;
            }
            if (nextOp == BlockOp.ELSE_IF || nextOp == BlockOp.ELSE) {
                return false;
            }
            return true;
        }
        if ((nextOp == BlockOp.ELSE_IF || nextOp == BlockOp.ELSE)
                && last.getOp() != BlockOp.IF
                && last.getOp() != BlockOp.ELSE_IF) {
            return false;
        }
        return true;
    }

    private void playSnapHoverDebounced() {
        long now = System.currentTimeMillis();
        if (now - lastSnapHoverSoundMs >= SNAP_HOVER_COOLDOWN_MS) {
            lastSnapHoverSoundMs = now;
            playSound(UiSoundEvent.SNAP_HOVER);
        }
    }

    private static double rectDistance(Rect a, Rect b) {
        int dx = Math.max(0, Math.max(a.x - b.right(), b.x - a.right()));
        int dy = Math.max(0, Math.max(a.y - b.bottom(), b.y - a.bottom()));
        return Math.hypot(dx, dy);
    }

    private double getEffectiveSnapEnterRadius() {
        float z = Math.max(0.15f, viewport.getZoom());
        return Math.max(SNAP_ENTER_RADIUS, Math.min(56.0, SNAP_ENTER_RADIUS / z));
    }

    private double getEffectiveSnapExitRadius() {
        float z = Math.max(0.15f, viewport.getZoom());
        double enter = getEffectiveSnapEnterRadius();
        return enter + Math.max(6.0, 6.0 / z);
    }

    private void updateEmptyHatAttachTarget(double mouseX, double mouseY) {
        if (draggedThread == null || !draggedThread.getBody().isEmpty() || lastLayout == null || mouseX < getCanvasLeft()) {
            hoveredHatAttachStack = null;
            return;
        }
        double hatX;
        double hatY;
        if (dragKind == DragKind.THREAD_HAT) {
            hatX = draggedThread.getX();
            hatY = draggedThread.getY();
        } else {
            int canvasX = getCanvasLeft();
            hatX = viewport.screenToWorldX(mouseX, canvasX) - dragGrabOffsetX;
            hatY = viewport.screenToWorldY(mouseY, 0) - dragGrabOffsetY;
        }
        int hatBottomY = (int) Math.round(hatY) + BlockLayoutEngine.HAT_CAP_HEIGHT + BlockLayoutEngine.HAT_HEADER_HEIGHT;
        int hatLeft = (int) Math.round(hatX);
        int hatW = 190;
        for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
            if (tl.thread == draggedThread) {
                hatW = tl.hatHeaderBounds.w;
                break;
            }
        }
        Rect hatSeam = new Rect(hatLeft, hatBottomY - 3, hatW, 6);

        double enterRadius = getEffectiveSnapEnterRadius();
        double exitRadius = getEffectiveSnapExitRadius();
        FloatingStack prev = hoveredHatAttachStack;
        FloatingStack chosen = null;
        double prevDist = Double.MAX_VALUE;
        double bestOtherDist = enterRadius;
        FloatingStack bestOther = null;

        for (BlockLayoutEngine.FloatingStackLayout fl : lastLayout.floatingStacks) {
            if (fl.blocks.isEmpty() || fl.totalBounds == null) {
                continue;
            }
            BlockOp firstOp = fl.blocks.get(0).block.getOp();
            if (firstOp == BlockOp.ELSE_IF || firstOp == BlockOp.ELSE) {
                continue;
            }
            int stackW = fl.blocks.get(0).headerBounds.w;
            Rect stackTopSeam = new Rect(fl.totalBounds.x, fl.totalBounds.y - 3, stackW, 6);
            double dist = rectDistance(hatSeam, stackTopSeam);
            if (fl.stack == prev) {
                prevDist = dist;
            } else if (dist <= bestOtherDist) {
                bestOtherDist = dist;
                bestOther = fl.stack;
            }
        }
        if (prev != null && prevDist <= exitRadius) {
            chosen = prev;
        }
        if (bestOther != null && (chosen == null || bestOtherDist + 4.0 < prevDist)) {
            chosen = bestOther;
        }
        hoveredHatAttachStack = chosen;
        if (chosen != null && chosen != prev) {
            playSnapHoverDebounced();
        }
    }

    private void updateActiveSnapTarget(double mouseX, double mouseY) {
        SnapTarget prevActive = activeSnapTarget;
        activeSnapTarget = null;
        rejectedElseChainNearInvalidPrev = false;
        int canvasX = getCanvasLeft();
        if (lastLayout == null || mouseX < canvasX) {
            lastHoveredSnapTarget = null;
            return;
        }
        double worldX = viewport.screenToWorldX(mouseX, canvasX);
        double worldY = viewport.screenToWorldY(mouseY, 0);
        double enterRadius = getEffectiveSnapEnterRadius();
        double exitRadius = getEffectiveSnapExitRadius();

        if (dragKind == DragKind.CANVAS_BLOCK || dragKind == DragKind.PALETTE_BLOCK) {
            List<SnapTarget> candidateSnaps = dragBaseStatementSnaps.isEmpty()
                    ? lastLayout.statementSnapTargets
                    : dragBaseStatementSnaps;
            SnapTarget prevStmt = (prevActive != null && prevActive.getKind() == SnapTarget.Kind.STATEMENT_INSERT)
                    ? prevActive : null;
            double prevDist = Double.MAX_VALUE;
            SnapTarget bestOther = null;
            double bestOtherDist = enterRadius;
            boolean isElseChain = !draggedBlockChain.isEmpty()
                    && (draggedBlockChain.get(0).getOp() == BlockOp.ELSE_IF
                    || draggedBlockChain.get(0).getOp() == BlockOp.ELSE);

            for (SnapTarget target : candidateSnaps) {
                if (target.getOwnerCBlock() != null && chainContainsSubtree(target.getOwnerCBlock())) {
                    continue;
                }
                double dist = distanceToRect(worldX, worldY, target.getHighlightRect());
                if (!canInsertChainAt(draggedBlockChain, target.getTargetList(), target.getInsertIndex())) {
                    if (isElseChain && dist <= enterRadius) {
                        rejectedElseChainNearInvalidPrev = true;
                    }
                    continue;
                }
                if (prevStmt != null && isSameSnapTarget(prevStmt, target)) {
                    prevDist = dist;
                } else if (dist <= bestOtherDist) {
                    bestOtherDist = dist;
                    bestOther = target;
                }
            }
            if (prevStmt != null && prevDist <= exitRadius) {
                activeSnapTarget = prevStmt;
            }
            if (bestOther != null && (activeSnapTarget == null || bestOtherDist + 4.0 < prevDist)) {
                activeSnapTarget = bestOther;
            }
        } else if ((dragKind == DragKind.PALETTE_EXPR
                || dragKind == DragKind.CANVAS_EXPR
                || dragKind == DragKind.SLOT_EXPR) && draggedExpr != null) {
            SnapTarget prevExpr = (prevActive != null && prevActive.getKind() == SnapTarget.Kind.EXPR_REPLACE)
                    ? prevActive : null;
            double prevDist = Double.MAX_VALUE;
            boolean prevContained = false;

            SnapTarget bestContained = null;
            int bestContainedArea = Integer.MAX_VALUE;
            SnapTarget bestNearby = null;
            double bestDist = enterRadius;

            for (SnapTarget target : lastLayout.exprSnapTargets) {
                ParamSlot slot = target.getTargetExprSlot();
                if (slot == null || slot.getExprValue() == draggedExpr || !slot.acceptsExpr(draggedExpr)) {
                    continue;
                }
                Rect hr = target.getHighlightRect();
                boolean contained = hr.contains(worldX, worldY);
                double dist = contained ? 0.0 : distanceToRect(worldX, worldY, hr);
                if (prevExpr != null && isSameSnapTarget(prevExpr, target)) {
                    prevContained = contained;
                    prevDist = dist;
                }
                if (contained) {
                    int area = hr.w * hr.h;
                    if (bestContained == null || area < bestContainedArea) {
                        bestContained = target;
                        bestContainedArea = area;
                    }
                } else if (dist <= bestDist) {
                    bestDist = dist;
                    bestNearby = target;
                }
            }
            if (bestContained != null) {
                activeSnapTarget = bestContained;
            } else if (prevExpr != null && (prevContained || prevDist <= exitRadius)) {
                activeSnapTarget = (bestNearby != null && bestDist + 4.0 < prevDist) ? bestNearby : prevExpr;
            } else {
                activeSnapTarget = bestNearby;
            }
        }

        if (activeSnapTarget != null && !isSameSnapTarget(activeSnapTarget, lastHoveredSnapTarget)) {
            playSnapHoverDebounced();
        }
        lastHoveredSnapTarget = activeSnapTarget;
    }

    private static boolean isSameSnapTarget(SnapTarget a, SnapTarget b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null || a.getKind() != b.getKind()) {
            return false;
        }
        if (a.getKind() == SnapTarget.Kind.STATEMENT_INSERT) {
            return a.getTargetList() == b.getTargetList() && a.getInsertIndex() == b.getInsertIndex();
        }
        return a.getTargetExprSlot() == b.getTargetExprSlot();
    }

    private boolean chainContainsSubtree(EditorBlock target) {
        for (EditorBlock b : draggedBlockChain) {
            if (b.containsSubtreeBlock(target)) {
                return true;
            }
        }
        return false;
    }

    private void finishActiveDrag(double mouseX, double mouseY) {
        int canvasX = getCanvasLeft();
        boolean overTrash = mouseX < canvasX;
        double worldX = viewport.screenToWorldX(mouseX, canvasX);
        double worldY = viewport.screenToWorldY(mouseY, 0);
        double dropAnchorX = worldX - dragGrabOffsetX;
        double dropAnchorY = worldY - dragGrabOffsetY;

        switch (dragKind) {
            case MARQUEE_SELECT:
                break;
            case MULTI_GROUP:
                if (overTrash) {
                    for (GroupThreadItem item : groupDragThreads) {
                        document.getThreads().remove(item.thread);
                    }
                    for (GroupStackItem item : groupDragStacks) {
                        document.getFloatingStacks().remove(item.stack);
                    }
                    for (GroupExprItem item : groupDragExprs) {
                        document.getFloatingExprs().remove(item.floatingExpr);
                    }
                    clearSelection();
                    pruneEmptyFloatingStacks();
                    playSound(UiSoundEvent.DELETE_BLOCK);
                    setStatus("已删除所选内容", 0xFFFACC15);
                } else if (isSingleStackGroupDrag()
                        && activeSnapTarget != null
                        && activeSnapTarget.getKind() == SnapTarget.Kind.STATEMENT_INSERT) {
                    FloatingStack solo = groupDragStacks.get(0).stack;
                    List<EditorBlock> list = activeSnapTarget.getTargetList();
                    int idx = Math.max(0, Math.min(list.size(), activeSnapTarget.getInsertIndex()));
                    list.addAll(idx, solo.getBlocks());
                    document.getFloatingStacks().remove(solo);
                    pruneEmptyFloatingStacks();
                    playSound(UiSoundEvent.SNAP_BLOCK);
                    setStatus("已连接", 0xFF4ADE80);
                } else {
                    playSound(UiSoundEvent.SNAP_BLOCK);
                }
                break;
            case CUSTOM_DEF_HAT:
                if (overTrash && draggedCustomDef != null) {
                    requestDeleteCustomDef(draggedCustomDef, true, true);
                } else {
                    playSound(UiSoundEvent.SNAP_BLOCK);
                }
                break;
            case THREAD_HAT:
                if (overTrash && draggedThread != null) {
                    document.getThreads().remove(draggedThread);
                    clearSelection();
                    playSound(UiSoundEvent.DELETE_BLOCK);
                    setStatus("已删除线程", 0xFFFACC15);
                } else if (!overTrash && draggedThread != null && draggedThread.getBody().isEmpty()
                        && hoveredHatAttachStack != null) {
                    draggedThread.getBody().addAll(hoveredHatAttachStack.getBlocks());
                    draggedThread.setX(hoveredHatAttachStack.getX());
                    draggedThread.setY(hoveredHatAttachStack.getY()
                            - (BlockLayoutEngine.HAT_CAP_HEIGHT + BlockLayoutEngine.HAT_HEADER_HEIGHT));
                    document.getFloatingStacks().remove(hoveredHatAttachStack);
                    selectThread(draggedThread);
                    playSound(UiSoundEvent.SNAP_BLOCK);
                    setStatus("已连接到线程", 0xFF4ADE80);
                } else {
                    playSound(UiSoundEvent.SNAP_BLOCK);
                }
                break;
            case CANVAS_BLOCK:
                if (overTrash) {
                    clearSelection();
                    pruneEmptyFloatingStacks();
                    playSound(UiSoundEvent.DELETE_BLOCK);
                    setStatus("已删除指令", 0xFFFACC15);
                } else if (activeSnapTarget != null
                        && activeSnapTarget.getKind() == SnapTarget.Kind.STATEMENT_INSERT
                        && !draggedBlockChain.isEmpty()) {
                    List<EditorBlock> list = activeSnapTarget.getTargetList();
                    int idx = Math.max(0, Math.min(list.size(), activeSnapTarget.getInsertIndex()));
                    list.addAll(idx, draggedBlockChain);
                    selectedThread = activeSnapTarget.getOwnerThread();
                    selectedBlock = draggedBlockChain.get(0);
                    selectedParentList = list;
                    selectedIndexInParent = idx;
                    selectedFloatingExpr = null;
                    pruneEmptyFloatingStacks();
                    playSound(UiSoundEvent.SNAP_BLOCK);
                    setStatus("已连接", 0xFF4ADE80);
                } else if (!draggedBlockChain.isEmpty()) {
                    FloatingStack fs = new FloatingStack(dropAnchorX, dropAnchorY);
                    fs.getBlocks().addAll(draggedBlockChain);
                    document.getFloatingStacks().add(fs);
                    selectedThread = null;
                    selectedBlock = draggedBlockChain.get(0);
                    selectedParentList = fs.getBlocks();
                    selectedIndexInParent = 0;
                    selectedFloatingExpr = null;
                    pruneEmptyFloatingStacks();
                    playSound(UiSoundEvent.SNAP_BLOCK);
                    if (rejectedElseChainNearInvalidPrev) {
                        setStatus("else 须接在 if / else if 后", 0xFFFACC15);
                    } else {
                        setStatus("已注释（未连接）", 0xFF94A3B8);
                    }
                }
                break;
            case PALETTE_THREAD:
                if (!overTrash && draggedThread != null) {
                    undoRedo.pushSnapshot(document);
                    if (hoveredHatAttachStack != null && draggedThread.getBody().isEmpty()) {
                        draggedThread.getBody().addAll(hoveredHatAttachStack.getBlocks());
                        draggedThread.setX(hoveredHatAttachStack.getX());
                        draggedThread.setY(hoveredHatAttachStack.getY()
                                - (BlockLayoutEngine.HAT_CAP_HEIGHT + BlockLayoutEngine.HAT_HEADER_HEIGHT));
                        document.getFloatingStacks().remove(hoveredHatAttachStack);
                        selectThread(draggedThread);
                        playSound(UiSoundEvent.SNAP_BLOCK);
                        setStatus("已连接到线程", 0xFF4ADE80);
                    } else {
                        draggedThread.setX(dropAnchorX);
                        draggedThread.setY(dropAnchorY);
                        document.getThreads().add(draggedThread);
                        selectThread(draggedThread);
                        playSound(UiSoundEvent.SNAP_BLOCK);
                        setStatus("已添加线程", 0xFF4ADE80);
                    }
                }
                break;
            case PALETTE_BLOCK:
                if (!overTrash && activeSnapTarget != null
                        && activeSnapTarget.getKind() == SnapTarget.Kind.STATEMENT_INSERT
                        && !draggedBlockChain.isEmpty()) {
                    undoRedo.pushSnapshot(document);
                    List<EditorBlock> list = activeSnapTarget.getTargetList();
                    int idx = Math.max(0, Math.min(list.size(), activeSnapTarget.getInsertIndex()));
                    list.addAll(idx, draggedBlockChain);
                    selectedThread = activeSnapTarget.getOwnerThread();
                    selectedBlock = draggedBlockChain.get(0);
                    selectedParentList = list;
                    selectedIndexInParent = idx;
                    selectedFloatingExpr = null;
                    playSound(UiSoundEvent.SNAP_BLOCK);
                    setStatus("已连接", 0xFF4ADE80);
                } else if (!overTrash && !draggedBlockChain.isEmpty()) {
                    undoRedo.pushSnapshot(document);
                    FloatingStack fs = new FloatingStack(dropAnchorX, dropAnchorY);
                    fs.getBlocks().addAll(draggedBlockChain);
                    document.getFloatingStacks().add(fs);
                    selectedThread = null;
                    selectedBlock = draggedBlockChain.get(0);
                    selectedParentList = fs.getBlocks();
                    selectedIndexInParent = 0;
                    selectedFloatingExpr = null;
                    playSound(UiSoundEvent.SNAP_BLOCK);
                    if (rejectedElseChainNearInvalidPrev) {
                        setStatus("else 须接在 if / else if 后", 0xFFFACC15);
                    } else {
                        setStatus("已独立放置", 0xFF94A3B8);
                    }
                }
                break;
            case PALETTE_EXPR:
                if (!overTrash && activeSnapTarget != null
                        && activeSnapTarget.getKind() == SnapTarget.Kind.EXPR_REPLACE) {
                    undoRedo.pushSnapshot(document);
                    assignExprToSlotWithPopOut(activeSnapTarget.getTargetExprSlot(), draggedExpr);
                    playSound(UiSoundEvent.SNAP_BLOCK);
                } else if (!overTrash && draggedExpr != null) {
                    if (isOverIncompatibleExprSlot(worldX, worldY, draggedExpr)) {
                        playSound(UiSoundEvent.ERROR_BEEP);
                        setStatus("形状不匹配", 0xFFF87171);
                    } else {
                        undoRedo.pushSnapshot(document);
                        FloatingExpr placed = new FloatingExpr(dropAnchorX, dropAnchorY, draggedExpr);
                        document.getFloatingExprs().add(placed);
                        selectFloatingExpr(placed);
                        playSound(UiSoundEvent.SNAP_BLOCK);
                        setStatus("已独立放置", 0xFF94A3B8);
                    }
                }
                break;
            case CANVAS_EXPR:
                if (overTrash) {
                    clearSelection();
                    playSound(UiSoundEvent.DELETE_BLOCK);
                    setStatus("已删除表达式", 0xFFFACC15);
                } else if (activeSnapTarget != null
                        && activeSnapTarget.getKind() == SnapTarget.Kind.EXPR_REPLACE
                        && draggedExpr != null) {
                    assignExprToSlotWithPopOut(activeSnapTarget.getTargetExprSlot(), draggedExpr);
                    clearSelection();
                    playSound(UiSoundEvent.SNAP_BLOCK);
                } else if (draggedExpr != null) {
                    if (isOverIncompatibleExprSlot(worldX, worldY, draggedExpr) && draggedFloatingExpr != null) {
                        document.getFloatingExprs().add(draggedFloatingExpr);
                        playSound(UiSoundEvent.ERROR_BEEP);
                        setStatus("形状不匹配", 0xFFF87171);
                    } else {
                        FloatingExpr placed = new FloatingExpr(dropAnchorX, dropAnchorY, draggedExpr);
                        document.getFloatingExprs().add(placed);
                        selectFloatingExpr(placed);
                        playSound(UiSoundEvent.SNAP_BLOCK);
                        setStatus("已独立放置", 0xFF94A3B8);
                    }
                }
                break;
            case SLOT_EXPR:
                boolean fromLocalSource = pendingExprSlot != null
                        && pendingExprSlot.getKind() == ParamSlot.ParamKind.LOCAL_VAR_SOURCE;
                if (overTrash) {
                    clearSelection();
                    playSound(UiSoundEvent.DELETE_BLOCK);
                    setStatus(fromLocalSource ? "已取消局部变量复制" : "已移除表达式", 0xFFFACC15);
                } else if (activeSnapTarget != null
                        && activeSnapTarget.getKind() == SnapTarget.Kind.EXPR_REPLACE
                        && draggedExpr != null) {
                    if (fromLocalSource) {
                        undoRedo.pushSnapshot(document);
                    }
                    assignExprToSlotWithPopOut(activeSnapTarget.getTargetExprSlot(), draggedExpr);
                    playSound(UiSoundEvent.SNAP_BLOCK);
                } else if (draggedExpr != null) {
                    if (isOverIncompatibleExprSlot(worldX, worldY, draggedExpr) && pendingExprSlot != null) {
                        if (!fromLocalSource) {
                            if (pendingExprSlot.getKind() == ParamSlot.ParamKind.VAR_SLOT) {
                                pendingExprSlot.setTextValue(draggedExpr.getName());
                            } else {
                                pendingExprSlot.setExprValue(draggedExpr);
                            }
                        }
                        playSound(UiSoundEvent.ERROR_BEEP);
                        setStatus("形状不匹配", 0xFFF87171);
                    } else {
                        if (fromLocalSource) {
                            undoRedo.pushSnapshot(document);
                        }
                        FloatingExpr placed = new FloatingExpr(dropAnchorX, dropAnchorY, draggedExpr);
                        document.getFloatingExprs().add(placed);
                        selectFloatingExpr(placed);
                        playSound(UiSoundEvent.SNAP_BLOCK);
                        setStatus(fromLocalSource ? "已复制局部变量" : "已提取表达式", 0xFF94A3B8);
                    }
                }
                break;
            default:
                break;
        }
        revalidateDocument();
    }

    private void assignExprToSlotWithPopOut(ParamSlot slot, EditorExpr newExpr) {
        if (slot == null) {
            return;
        }
        if (slot.getKind() == ParamSlot.ParamKind.VAR_SLOT) {
            if (newExpr != null && newExpr.getOp() == ExprOp.GET_VAR && newExpr.getName() != null) {
                slot.setTextValue(newExpr.getName());
            }
            return;
        }
        EditorExpr displaced = slot.getExprValue();
        slot.setExprValue(newExpr);
        if (displaced != null && displaced != newExpr && !isTrivialLiteral(displaced)) {
            Rect sb = slot.getBounds();
            document.getFloatingExprs().add(new FloatingExpr(sb.right() + 18.0, Math.max(8.0, sb.y - 18.0), displaced));
        }
    }

    private static boolean isTrivialLiteral(EditorExpr expr) {
        ExprOp op = expr.getOp();
        return op == ExprOp.CONST_NUMBER || op == ExprOp.CONST_STRING || op == ExprOp.CONST_BOOL;
    }

    private void duplicateSelectedSingle() {
        if (hasMultiSelection()) {
            duplicateMultiSelection();
            return;
        }
        if (selectedBlock != null && selectedParentList != null
                && selectedIndexInParent >= 0 && selectedIndexInParent < selectedParentList.size()) {
            undoRedo.pushSnapshot(document);
            EditorBlock copy = selectedBlock.deepCopy(true);
            int insertIdx = selectedIndexInParent + 1;
            selectedParentList.add(insertIdx, copy);
            selectedBlock = copy;
            selectedIndexInParent = insertIdx;
            selectedFloatingExpr = null;
            playSound(UiSoundEvent.DUPLICATE_BLOCK);
            revalidateDocument();
            setStatus("已复制单条指令", 0xFF4ADE80);
            return;
        }
        if (selectedFloatingExpr != null) {
            undoRedo.pushSnapshot(document);
            FloatingExpr copy = new FloatingExpr(
                    selectedFloatingExpr.getX() + 16.0,
                    selectedFloatingExpr.getY() + 24.0,
                    selectedFloatingExpr.getExpr() != null ? selectedFloatingExpr.getExpr().deepCopy() : null
            );
            document.getFloatingExprs().add(copy);
            selectFloatingExpr(copy);
            playSound(UiSoundEvent.DUPLICATE_BLOCK);
            revalidateDocument();
            setStatus("已复制表达式", 0xFF4ADE80);
            return;
        }
        if (selectedThread != null) {
            undoRedo.pushSnapshot(document);
            EditorThread copy = selectedThread.deepCopy(true);
            copy.setX(selectedThread.getX() + 28.0);
            copy.setY(selectedThread.getY() + 28.0);
            document.getThreads().add(copy);
            selectThread(copy);
            playSound(UiSoundEvent.DUPLICATE_BLOCK);
            revalidateDocument();
            setStatus("已复制线程", 0xFF4ADE80);
        }
    }

    private void duplicateSelectedStack() {
        if (selectedBlock != null && selectedParentList != null
                && selectedIndexInParent >= 0 && selectedIndexInParent < selectedParentList.size()) {
            undoRedo.pushSnapshot(document);
            List<EditorBlock> clones = new ArrayList<EditorBlock>();
            for (int i = selectedIndexInParent; i < selectedParentList.size(); i++) {
                clones.add(selectedParentList.get(i).deepCopy(true));
            }
            selectedParentList.addAll(clones);
            playSound(UiSoundEvent.DUPLICATE_BLOCK);
            revalidateDocument();
            setStatus("已复制指令栈 (" + clones.size() + ")", 0xFF4ADE80);
            return;
        }
        duplicateSelectedSingle();
    }

    private boolean deleteCurrentSelection() {
        if (hasMultiSelection()) {
            return deleteMultiSelection();
        }
        if (selectedBlock != null && selectedParentList != null
                && selectedIndexInParent >= 0 && selectedIndexInParent < selectedParentList.size()) {
            undoRedo.pushSnapshot(document);
            selectedParentList.remove(selectedIndexInParent);
            pruneEmptyFloatingStacks();
            clearSelection();
            playSound(UiSoundEvent.DELETE_BLOCK);
            revalidateDocument();
            setStatus("已删除指令", 0xFFFACC15);
            return true;
        }
        if (selectedFloatingExpr != null) {
            undoRedo.pushSnapshot(document);
            document.getFloatingExprs().remove(selectedFloatingExpr);
            clearSelection();
            playSound(UiSoundEvent.DELETE_BLOCK);
            revalidateDocument();
            setStatus("已删除表达式", 0xFFFACC15);
            return true;
        }
        if (selectedCustomDef != null) {
            requestDeleteCustomDef(selectedCustomDef, false, false);
            return true;
        }
        if (selectedThread != null) {
            undoRedo.pushSnapshot(document);
            document.getThreads().remove(selectedThread);
            clearSelection();
            playSound(UiSoundEvent.DELETE_BLOCK);
            revalidateDocument();
            setStatus("已删除线程", 0xFFFACC15);
            return true;
        }
        return false;
    }

    private boolean isOverIncompatibleExprSlot(double worldX, double worldY, EditorExpr candidate) {
        if (lastLayout == null || candidate == null) {
            return false;
        }
        for (SnapTarget target : lastLayout.exprSnapTargets) {
            ParamSlot slot = target.getTargetExprSlot();
            if (slot != null
                    && target.getHighlightRect().contains(worldX, worldY)
                    && !slot.acceptsExpr(candidate)) {
                return true;
            }
        }
        return false;
    }

    private void pruneEmptyFloatingStacks() {
        for (Iterator<FloatingStack> it = document.getFloatingStacks().iterator(); it.hasNext(); ) {
            if (it.next().getBlocks().isEmpty()) {
                it.remove();
            }
        }
    }

    private void clearDragState() {
        if (drawerAutoCollapsedByDrag) {
            setDrawerOpenPreservingCanvas(true);
            drawerAutoCollapsedByDrag = false;
        }
        dragKind = DragKind.NONE;
        dragActivated = false;
        draggedThread = null;
        draggedCustomDef = null;
        draggedBlock = null;
        draggedBlockChain.clear();
        blockOriginList = null;
        blockOriginIndex = -1;
        draggedExpr = null;
        draggedFloatingExpr = null;
        pendingExprSlot = null;
        dragGrabOffsetX = 0.0;
        dragGrabOffsetY = 0.0;
        dragPreviewLabel = null;
        activeSnapTarget = null;
        visualSnapTarget = null;
        lastHoveredSnapTarget = null;
        dragBaseStatementSnaps.clear();
        groupDragThreads.clear();
        groupDragStacks.clear();
        groupDragExprs.clear();
        pendingCollapseThread = null;
        pendingCollapseBlock = null;
        pendingCollapseBlockLayout = null;
        pendingCollapseExpr = null;
        marqueeBaseThreads.clear();
        marqueeBaseBlocks.clear();
        marqueeBaseExprs.clear();
        rejectedElseChainNearInvalidPrev = false;
        hoveredHatAttachStack = null;
        lastSnapHoverSoundMs = 0L;
    }

    public void performUndo() {
        closeDropdown();
        clearCustomDeleteConfirm();
        EditorDocument prev = undoRedo.undo(document);
        if (prev != null) {
            this.document = prev;
            clearSelection();
            closeQuickFix();
            cancelInlineAndVarCreation();
            syncPaletteWithDocument();
            revalidateDocument();
            setStatus("已撤销", 0xFF38BDF8);
        }
    }

    public void performRedo() {
        closeDropdown();
        clearCustomDeleteConfirm();
        EditorDocument next = undoRedo.redo(document);
        if (next != null) {
            this.document = next;
            clearSelection();
            closeQuickFix();
            cancelInlineAndVarCreation();
            syncPaletteWithDocument();
            revalidateDocument();
            setStatus("已重做", 0xFF38BDF8);
        }
    }

    private void loadScriptByFile(String fileName) {
        if (host == null) {
            return;
        }
        try {
            ScriptIr ir = host.loadScript(fileName);
            loadDocumentFromIr(ir, fileName);
        } catch (Exception e) {
            playSound(UiSoundEvent.ERROR_BEEP);
            setStatus("加载失败: " + e.getMessage(), 0xFFF87171);
        }
    }

    private boolean saveCurrentScript(boolean activate) {
        if (host == null) {
            return false;
        }
        try {
            ScriptIr ir = document.toScriptIr();
            String file = (currentFileName == null || currentFileName.trim().isEmpty())
                    ? ir.getScriptName() + ".json"
                    : currentFileName;
            host.saveScript(file, ir, activate);
            this.currentFileName = file.endsWith(".json") ? file : file + ".json";
            markDocumentClean();
            setStatus(activate ? "已保存并运行" : "已保存", 0xFF4ADE80);
            return true;
        } catch (Exception e) {
            playSound(UiSoundEvent.ERROR_BEEP);
            setStatus("保存失败: " + e.getMessage(), 0xFFF87171);
            return false;
        }
    }

    private boolean isButtonEnabled(String id) {
        if ("undo".equals(id)) return undoRedo.canUndo();
        if ("redo".equals(id)) return undoRedo.canRedo();
        return true;
    }

    private void selectThread(EditorThread thread) {
        selectedThreads.clear();
        selectedBlocks.clear();
        selectedFloatingExprs.clear();
        if (thread != null) {
            selectedThreads.add(thread);
        }
        this.selectedThread = thread;
        this.selectedBlock = null;
        this.selectedParentList = null;
        this.selectedIndexInParent = -1;
        this.selectedFloatingExpr = null;
    }

    private void selectBlock(EditorThread ownerThread, BlockLayoutEngine.BlockLayout bl) {
        selectedThreads.clear();
        selectedBlocks.clear();
        selectedFloatingExprs.clear();
        if (bl != null && bl.block != null) {
            selectedBlocks.add(bl.block);
        }
        this.selectedThread = ownerThread;
        this.selectedBlock = bl != null ? bl.block : null;
        this.selectedParentList = bl != null ? bl.parentList : null;
        this.selectedIndexInParent = bl != null ? bl.indexInParent : -1;
        this.selectedFloatingExpr = null;
    }

    private void selectFloatingExpr(FloatingExpr expr) {
        selectedThreads.clear();
        selectedBlocks.clear();
        selectedFloatingExprs.clear();
        if (expr != null) {
            selectedFloatingExprs.add(expr);
        }
        this.selectedThread = null;
        this.selectedBlock = null;
        this.selectedParentList = null;
        this.selectedIndexInParent = -1;
        this.selectedFloatingExpr = expr;
    }

    private void clearSelection() {
        selectedThreads.clear();
        selectedBlocks.clear();
        selectedFloatingExprs.clear();
        this.selectedThread = null;
        this.selectedCustomDef = null;
        this.selectedBlock = null;
        this.selectedParentList = null;
        this.selectedIndexInParent = -1;
        this.selectedFloatingExpr = null;
    }

    private boolean isThreadSelected(EditorThread t) {
        return t != null && containsIdentity(selectedThreads, t);
    }

    private boolean isBlockSelected(EditorBlock b) {
        return b != null && containsIdentity(selectedBlocks, b);
    }

    private boolean isFloatingExprSelected(FloatingExpr fe) {
        return fe != null && containsIdentity(selectedFloatingExprs, fe);
    }

    private static <T> boolean containsIdentity(List<T> list, T item) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == item) {
                return true;
            }
        }
        return false;
    }

    private static <T> boolean removeIdentity(List<T> list, T item) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == item) {
                list.remove(i);
                return true;
            }
        }
        return false;
    }

    private static <T> void addIdentityUnique(List<T> list, T item) {
        if (item != null && !containsIdentity(list, item)) {
            list.add(item);
        }
    }

    public int getTotalSelectedCount() {
        return selectedThreads.size() + selectedBlocks.size() + selectedFloatingExprs.size();
    }

    private boolean hasMultiSelection() {
        return getTotalSelectedCount() > 1;
    }

    private void toggleThreadSelection(EditorThread t) {
        if (!removeIdentity(selectedThreads, t)) {
            addIdentityUnique(selectedThreads, t);
        }
        syncSingleSelectionFields();
    }

    private void toggleBlockSelection(EditorBlock b) {
        if (!removeIdentity(selectedBlocks, b)) {
            addIdentityUnique(selectedBlocks, b);
        }
        syncSingleSelectionFields();
    }

    private void toggleFloatingExprSelection(FloatingExpr fe) {
        if (!removeIdentity(selectedFloatingExprs, fe)) {
            addIdentityUnique(selectedFloatingExprs, fe);
        }
        syncSingleSelectionFields();
    }

    private void syncSingleSelectionFields() {
        if (getTotalSelectedCount() != 1) {
            this.selectedThread = null;
            this.selectedBlock = null;
            this.selectedParentList = null;
            this.selectedIndexInParent = -1;
            this.selectedFloatingExpr = null;
            return;
        }
        if (!selectedThreads.isEmpty()) {
            this.selectedThread = selectedThreads.get(0);
            this.selectedBlock = null;
            this.selectedParentList = null;
            this.selectedIndexInParent = -1;
            this.selectedFloatingExpr = null;
            return;
        }
        if (!selectedFloatingExprs.isEmpty()) {
            this.selectedThread = null;
            this.selectedBlock = null;
            this.selectedParentList = null;
            this.selectedIndexInParent = -1;
            this.selectedFloatingExpr = selectedFloatingExprs.get(0);
            return;
        }
        EditorBlock solo = selectedBlocks.get(0);
        BlockLayoutEngine.BlockLayout found = findBlockLayoutByRef(solo);
        this.selectedThread = found != null ? found.ownerThread : null;
        this.selectedBlock = solo;
        this.selectedParentList = found != null ? found.parentList : null;
        this.selectedIndexInParent = found != null ? found.indexInParent : -1;
        this.selectedFloatingExpr = null;
    }

    private BlockLayoutEngine.BlockLayout findBlockLayoutByRef(EditorBlock target) {
        if (lastLayout == null || target == null) {
            return null;
        }
        for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
            for (BlockLayoutEngine.BlockLayout bl : tl.blocks) {
                if (bl.block == target) {
                    return bl;
                }
            }
        }
        for (BlockLayoutEngine.FloatingStackLayout fl : lastLayout.floatingStacks) {
            for (BlockLayoutEngine.BlockLayout bl : fl.blocks) {
                if (bl.block == target) {
                    return bl;
                }
            }
        }
        return null;
    }

    private void beginMultiGroupDrag(
            double mouseX,
            double mouseY,
            EditorThread collapseThread,
            EditorBlock collapseBlock,
            BlockLayoutEngine.BlockLayout collapseBlockLayout,
            FloatingExpr collapseExpr
    ) {
        this.dragKind = DragKind.MULTI_GROUP;
        this.dragActivated = false;
        this.dragStartX = mouseX;
        this.dragStartY = mouseY;
        this.pendingCollapseThread = collapseThread;
        this.pendingCollapseBlock = collapseBlock;
        this.pendingCollapseBlockLayout = collapseBlockLayout;
        this.pendingCollapseExpr = collapseExpr;
    }

    private static boolean rectsIntersect(Rect a, Rect b) {
        return a.x < b.right() && a.right() > b.x && a.y < b.bottom() && a.bottom() > b.y;
    }

    private static boolean blockFrameIntersects(BlockLayoutEngine.BlockLayout bl, Rect area) {
        if (rectsIntersect(bl.headerBounds, area)) {
            return true;
        }
        if (bl.footerBounds != null && rectsIntersect(bl.footerBounds, area)) {
            return true;
        }
        if (bl.block.isCBlock()) {
            int spineH = Math.max(0, bl.totalBounds.bottom() - bl.headerBounds.bottom());
            if (spineH > 0) {
                Rect spine = new Rect(bl.headerBounds.x, bl.headerBounds.bottom(), BlockLayoutEngine.C_SPINE_WIDTH, spineH);
                if (rectsIntersect(spine, area)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void updateMarqueeSelection() {
        if (lastLayout == null) {
            return;
        }
        int canvasX = getCanvasLeft();
        double wx1 = viewport.screenToWorldX(Math.min(dragStartX, marqueeCurX), canvasX);
        double wy1 = viewport.screenToWorldY(Math.min(dragStartY, marqueeCurY), 0);
        double wx2 = viewport.screenToWorldX(Math.max(dragStartX, marqueeCurX), canvasX);
        double wy2 = viewport.screenToWorldY(Math.max(dragStartY, marqueeCurY), 0);
        Rect marqueeWorld = new Rect(
                (int) Math.floor(wx1),
                (int) Math.floor(wy1),
                Math.max(1, (int) Math.ceil(wx2 - wx1)),
                Math.max(1, (int) Math.ceil(wy2 - wy1))
        );

        selectedThreads.clear();
        selectedBlocks.clear();
        selectedFloatingExprs.clear();
        if (marqueeAdditive) {
            selectedThreads.addAll(marqueeBaseThreads);
            selectedBlocks.addAll(marqueeBaseBlocks);
            selectedFloatingExprs.addAll(marqueeBaseExprs);
        }

        for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
            if (rectsIntersect(tl.hatCapBounds, marqueeWorld) || rectsIntersect(tl.hatHeaderBounds, marqueeWorld)) {
                addIdentityUnique(selectedThreads, tl.thread);
            }
            for (BlockLayoutEngine.BlockLayout bl : tl.blocks) {
                if (blockFrameIntersects(bl, marqueeWorld)) {
                    addIdentityUnique(selectedBlocks, bl.block);
                }
            }
        }
        for (BlockLayoutEngine.FloatingStackLayout fl : lastLayout.floatingStacks) {
            for (BlockLayoutEngine.BlockLayout bl : fl.blocks) {
                if (blockFrameIntersects(bl, marqueeWorld)) {
                    addIdentityUnique(selectedBlocks, bl.block);
                }
            }
        }
        for (BlockLayoutEngine.FloatingExprLayout fel : lastLayout.floatingExprs) {
            if (fel.exprLayout != null && rectsIntersect(fel.exprLayout.bounds, marqueeWorld)) {
                addIdentityUnique(selectedFloatingExprs, fel.floatingExpr);
            }
        }
        syncSingleSelectionFields();
    }

    private List<EditorBlock> computeIndependentSelectedBlocks() {
        List<EditorBlock> result = new ArrayList<EditorBlock>();
        for (EditorBlock b : selectedBlocks) {
            boolean insideSelectedThread = false;
            for (EditorThread t : selectedThreads) {
                if (blockListContainsSubtree(t.getBody(), b)) {
                    insideSelectedThread = true;
                    break;
                }
            }
            if (insideSelectedThread) {
                continue;
            }
            boolean strictDescendantOfOther = false;
            for (EditorBlock other : selectedBlocks) {
                if (other != b && other.containsSubtreeBlock(b)) {
                    strictDescendantOfOther = true;
                    break;
                }
            }
            if (!strictDescendantOfOther) {
                result.add(b);
            }
        }
        return result;
    }

    private static boolean blockListContainsSubtree(List<EditorBlock> list, EditorBlock target) {
        if (list == null) {
            return false;
        }
        for (EditorBlock b : list) {
            if (b.containsSubtreeBlock(target)) {
                return true;
            }
        }
        return false;
    }

    private void activateMultiGroupDrag() {
        undoRedo.pushSnapshot(document);
        groupDragThreads.clear();
        groupDragStacks.clear();
        groupDragExprs.clear();

        for (EditorThread t : selectedThreads) {
            groupDragThreads.add(new GroupThreadItem(t, t.getX(), t.getY()));
        }
        for (FloatingExpr fe : selectedFloatingExprs) {
            groupDragExprs.add(new GroupExprItem(fe, fe.getX(), fe.getY()));
        }

        List<EditorBlock> independent = computeIndependentSelectedBlocks();
        if (!independent.isEmpty()) {
            List<FloatingStack> existingStacks = new ArrayList<FloatingStack>(document.getFloatingStacks());
            for (FloatingStack fs : existingStacks) {
                List<EditorBlock> top = fs.getBlocks();
                boolean allSelected = !top.isEmpty();
                for (EditorBlock b : top) {
                    if (!containsIdentity(independent, b)) {
                        allSelected = false;
                        break;
                    }
                }
                if (allSelected) {
                    groupDragStacks.add(new GroupStackItem(fs, fs.getX(), fs.getY()));
                } else {
                    extractSelectedRunsToGroup(top, independent);
                }
            }
            for (EditorThread t : document.getThreads()) {
                if (!isThreadSelected(t)) {
                    extractSelectedRunsToGroup(t.getBody(), independent);
                }
            }
            pruneEmptyFloatingStacks();
        }

        dragBaseStatementSnaps.clear();
        if (isSingleStackGroupDrag()) {
            FloatingStack solo = groupDragStacks.get(0).stack;
            if (lastRenderContext != null) {
                BlockLayoutEngine.LayoutSnapshot baseLayout = layoutEngine.compute(document, lastRenderContext, null, null);
                for (SnapTarget st : baseLayout.statementSnapTargets) {
                    if (st.getOwnerFloatingStack() != solo) {
                        dragBaseStatementSnaps.add(st);
                    }
                }
            }
        }
    }

    private void extractSelectedRunsToGroup(List<EditorBlock> list, List<EditorBlock> independent) {
        if (list == null || list.isEmpty()) {
            return;
        }
        // First recurse into unselected C-blocks so nested selected runs extract safely
        for (EditorBlock b : list) {
            if (!containsIdentity(independent, b) && b.isCBlock()) {
                extractSelectedRunsToGroup(b.getDoBlocks(), independent);
                extractSelectedRunsToGroup(b.getElseBlocks(), independent);
            }
        }
        int i = 0;
        while (i < list.size()) {
            if (containsIdentity(independent, list.get(i))) {
                int start = i;
                while (i < list.size() && containsIdentity(independent, list.get(i))) {
                    i++;
                }
                EditorBlock first = list.get(start);
                BlockLayoutEngine.BlockLayout bl = findBlockLayoutByRef(first);
                double rx = bl != null ? bl.headerBounds.x : 120.0;
                double ry = bl != null ? bl.headerBounds.y : 120.0;
                FloatingStack fs = new FloatingStack(rx, ry);
                for (int k = start; k < i; k++) {
                    fs.getBlocks().add(list.remove(start));
                }
                document.getFloatingStacks().add(fs);
                groupDragStacks.add(new GroupStackItem(fs, rx, ry));
                i = start;
            } else {
                i++;
            }
        }
    }

    private boolean isSingleStackGroupDrag() {
        return groupDragThreads.isEmpty() && groupDragExprs.isEmpty() && groupDragStacks.size() == 1;
    }

    private void updateActiveSnapTargetForSoloGroup(double mouseX, double mouseY) {
        SnapTarget prevActive = activeSnapTarget;
        activeSnapTarget = null;
        int canvasX = getCanvasLeft();
        if (mouseX < canvasX || groupDragStacks.size() != 1) {
            lastHoveredSnapTarget = null;
            return;
        }
        FloatingStack solo = groupDragStacks.get(0).stack;
        if (solo.getBlocks().isEmpty()) {
            return;
        }
        double worldX = viewport.screenToWorldX(mouseX, canvasX);
        double worldY = viewport.screenToWorldY(mouseY, 0);
        double enterRadius = getEffectiveSnapEnterRadius();
        double exitRadius = getEffectiveSnapExitRadius();
        SnapTarget prevStmt = (prevActive != null && prevActive.getKind() == SnapTarget.Kind.STATEMENT_INSERT) ? prevActive : null;
        double prevDist = Double.MAX_VALUE;
        SnapTarget bestOther = null;
        double bestOtherDist = enterRadius;
        for (SnapTarget target : dragBaseStatementSnaps) {
            if (target.getOwnerFloatingStack() == solo) {
                continue;
            }
            if (!canInsertChainAt(solo.getBlocks(), target.getTargetList(), target.getInsertIndex())) {
                continue;
            }
            double dist = distanceToRect(worldX, worldY, target.getHighlightRect());
            if (prevStmt != null && isSameSnapTarget(prevStmt, target)) {
                prevDist = dist;
            } else if (dist <= bestOtherDist) {
                bestOtherDist = dist;
                bestOther = target;
            }
        }
        if (prevStmt != null && prevDist <= exitRadius) {
            activeSnapTarget = prevStmt;
        }
        if (bestOther != null && (activeSnapTarget == null || bestOtherDist + 4.0 < prevDist)) {
            activeSnapTarget = bestOther;
        }
        if (activeSnapTarget != null && !isSameSnapTarget(activeSnapTarget, lastHoveredSnapTarget)) {
            playSnapHoverDebounced();
        }
        lastHoveredSnapTarget = activeSnapTarget;
    }

    private boolean deleteMultiSelection() {
        undoRedo.pushSnapshot(document);
        for (EditorThread t : selectedThreads) {
            document.getThreads().remove(t);
        }
        List<EditorBlock> independent = computeIndependentSelectedBlocks();
        for (EditorThread t : document.getThreads()) {
            removeBlocksByIdentity(t.getBody(), independent);
        }
        for (FloatingStack fs : document.getFloatingStacks()) {
            removeBlocksByIdentity(fs.getBlocks(), independent);
        }
        for (FloatingExpr fe : selectedFloatingExprs) {
            document.getFloatingExprs().remove(fe);
        }
        pruneEmptyFloatingStacks();
        clearSelection();
        playSound(UiSoundEvent.DELETE_BLOCK);
        revalidateDocument();
        setStatus("已删除所选内容", 0xFFFACC15);
        return true;
    }

    private static void removeBlocksByIdentity(List<EditorBlock> list, List<EditorBlock> targets) {
        if (list == null || targets.isEmpty()) {
            return;
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            EditorBlock b = list.get(i);
            if (containsIdentity(targets, b)) {
                list.remove(i);
            } else if (b.isCBlock()) {
                removeBlocksByIdentity(b.getDoBlocks(), targets);
                removeBlocksByIdentity(b.getElseBlocks(), targets);
            }
        }
    }

    private void duplicateMultiSelection() {
        undoRedo.pushSnapshot(document);
        List<EditorThread> newThreads = new ArrayList<EditorThread>();
        List<EditorBlock> newBlocks = new ArrayList<EditorBlock>();
        List<FloatingExpr> newExprs = new ArrayList<FloatingExpr>();

        for (EditorThread t : selectedThreads) {
            EditorThread copy = t.deepCopy(true);
            copy.setX(t.getX() + 24.0);
            copy.setY(t.getY() + 24.0);
            document.getThreads().add(copy);
            newThreads.add(copy);
        }
        for (FloatingExpr fe : selectedFloatingExprs) {
            FloatingExpr copy = new FloatingExpr(
                    fe.getX() + 24.0,
                    fe.getY() + 24.0,
                    fe.getExpr() != null ? fe.getExpr().deepCopy() : null
            );
            document.getFloatingExprs().add(copy);
            newExprs.add(copy);
        }
        List<EditorBlock> independent = computeIndependentSelectedBlocks();
        if (!independent.isEmpty()) {
            for (EditorThread t : document.getThreads()) {
                if (!containsIdentity(selectedThreads, t) && !containsIdentity(newThreads, t)) {
                    cloneSelectedRunsFromList(t.getBody(), independent, newBlocks);
                }
            }
            List<FloatingStack> origStacks = new ArrayList<FloatingStack>(document.getFloatingStacks());
            for (FloatingStack fs : origStacks) {
                cloneSelectedRunsFromList(fs.getBlocks(), independent, newBlocks);
            }
        }

        selectedThreads.clear();
        selectedBlocks.clear();
        selectedFloatingExprs.clear();
        selectedThreads.addAll(newThreads);
        selectedBlocks.addAll(newBlocks);
        selectedFloatingExprs.addAll(newExprs);
        syncSingleSelectionFields();
        playSound(UiSoundEvent.DUPLICATE_BLOCK);
        revalidateDocument();
        setStatus("已复制所选内容 (" + getTotalSelectedCount() + ")", 0xFF4ADE80);
    }

    private void cloneSelectedRunsFromList(List<EditorBlock> list, List<EditorBlock> independent, List<EditorBlock> outNewBlocks) {
        if (list == null || list.isEmpty()) {
            return;
        }
        int i = 0;
        while (i < list.size()) {
            EditorBlock cur = list.get(i);
            if (containsIdentity(independent, cur)) {
                int start = i;
                while (i < list.size() && containsIdentity(independent, list.get(i))) {
                    i++;
                }
                BlockLayoutEngine.BlockLayout bl = findBlockLayoutByRef(cur);
                double rx = (bl != null ? bl.headerBounds.x : 120.0) + 24.0;
                double ry = (bl != null ? bl.headerBounds.y : 120.0) + 24.0;
                FloatingStack fs = new FloatingStack(rx, ry);
                for (int k = start; k < i; k++) {
                    EditorBlock clone = list.get(k).deepCopy(true);
                    fs.getBlocks().add(clone);
                    outNewBlocks.add(clone);
                }
                document.getFloatingStacks().add(fs);
            } else {
                if (cur.isCBlock()) {
                    cloneSelectedRunsFromList(cur.getDoBlocks(), independent, outNewBlocks);
                    cloneSelectedRunsFromList(cur.getElseBlocks(), independent, outNewBlocks);
                }
                i++;
            }
        }
    }

    public List<EditorThread> getSelectedThreads() {
        return Collections.unmodifiableList(selectedThreads);
    }

    public List<EditorBlock> getSelectedBlocks() {
        return Collections.unmodifiableList(selectedBlocks);
    }

    public List<FloatingExpr> getSelectedFloatingExprs() {
        return Collections.unmodifiableList(selectedFloatingExprs);
    }

    public boolean isMarqueeActive() {
        return dragKind == DragKind.MARQUEE_SELECT && dragActivated;
    }

    public void setCtrlHeld(boolean ctrlHeld) {
        this.ctrlHeld = ctrlHeld;
    }

    public void openQuickFix(ValidationIssue issue, EditorBlock block) {
        closeDropdown();
        this.activeQuickFixIssue = issue;
        this.activeQuickFixBlock = block;
        this.quickFixReplaceAll = false;
    }

    public void closeQuickFix() {
        this.activeQuickFixIssue = null;
        this.activeQuickFixBlock = null;
        this.quickFixSuggestionRects.clear();
    }

    private EditorBlock findBlockById(String blockId) {
        if (blockId == null || blockId.isEmpty() || lastLayout == null) {
            return null;
        }
        for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
            for (BlockLayoutEngine.BlockLayout bl : tl.blocks) {
                if (blockId.equals(bl.block.getId())) {
                    return bl.block;
                }
            }
        }
        return null;
    }

    private void rebuildIssueBadges(IRenderContext rc) {
        issueBadges.clear();
        if (lastLayout == null || lastValidationReport.isValid()) {
            return;
        }
        for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
            for (BlockLayoutEngine.BlockLayout bl : tl.blocks) {
                List<ValidationIssue> blockIssues = lastValidationReport.getIssuesForBlock(bl.block.getId());
                if (!blockIssues.isEmpty()) {
                    Rect hdr = bl.headerBounds;
                    int bw = Math.max(14, rc.measureTextWidth("!") + 8);
                    Rect badgeRect = new Rect(hdr.right() + 4, hdr.y + 2, bw, hdr.h - 4);
                    issueBadges.add(new IssueBadge(bl.block, blockIssues.get(0), badgeRect));
                }
            }
        }
    }

    private void rebuildQuickFixLayout(IRenderContext rc) {
        quickFixSuggestionRects.clear();
        if (activeQuickFixIssue == null) {
            return;
        }
        int fontH = Math.max(9, rc.getFontHeight());
        List<String> suggestions = activeQuickFixIssue.getSuggestions();
        int pw = Math.max(240, rc.measureTextWidth("Preflight Issue: " + activeQuickFixIssue.getMessage()) + 20);
        for (String s : suggestions) {
            pw = Math.max(pw, rc.measureTextWidth("-> " + s) + 28);
        }
        int itemH = fontH + 8;
        int headerH = 12 + fontH * 2;
        int replaceAllH = itemH + 6;
        int listH = suggestions.isEmpty() ? (fontH + 12) : suggestions.size() * (itemH + 4) + 4;
        int ph = headerH + replaceAllH + listH + 8;

        int canvasX = getCanvasLeft();
        int px = Math.min(screenWidth - pw - 10, Math.max(canvasX + 10, (screenWidth + canvasX - pw) / 2));
        int py = Math.min(screenHeight - ph - 10, 36);
        quickFixPopupRect = new Rect(px, py, pw, ph);
        quickFixReplaceAllRect = new Rect(px + 8, py + headerH, pw - 16, itemH);

        int sy = quickFixReplaceAllRect.bottom() + 6;
        for (int i = 0; i < suggestions.size(); i++) {
            quickFixSuggestionRects.add(new Rect(px + 8, sy + i * (itemH + 4), pw - 16, itemH));
        }
    }

    private void rebuildChromeHitboxes(IRenderContext rc) {
        // 1. Icon Rail buttons
        railButtons.clear();
        int ry = 4;
        int rh = 24;
        for (RailTab tab : RailTab.values()) {
            railButtons.add(new RailButton(tab.name(), tab, new Rect(0, ry, RAIL_WIDTH, rh), tab.zhTooltip, null));
            ry += rh + 2;
        }
        int bottomY = screenHeight - 28;
        railButtons.add(new RailButton(
                "settings",
                null,
                new Rect(0, bottomY, RAIL_WIDTH, 24),
                "生命周期与熔断设置",
                null
        ));
        if (!lastValidationReport.isValid()) {
            railButtons.add(new RailButton(
                    "issues",
                    null,
                    new Rect(0, bottomY - 26, RAIL_WIDTH, 24),
                    "Preflight ID 异常 (" + lastValidationReport.getIssues().size() + ")",
                    null
            ));
        }

        // 2. Drawer header close button
        drawerCloseRect = new Rect(RAIL_WIDTH + DRAWER_WIDTH - 22, 4, 18, DRAWER_HEADER_HEIGHT - 8);

        // 3. Menu drawer or WYSIWYG Palette drawer buttons
        menuButtons.clear();
        loadScriptRects.clear();
        paletteButtons.clear();
        addVariableButtonRect = new Rect(0, 0, 0, 0);
        createCustomButtonRect = new Rect(0, 0, 0, 0);
        totalPaletteContentHeight = 0;

        if (activeRailTab == RailTab.MENU) {
            int x = RAIL_WIDTH + 10;
            int w = DRAWER_WIDTH - 20;
            int y = DRAWER_HEADER_HEIGHT + 8 - menuScrollOffset;
            int btnH = 20;
            int gap = 5;

            scriptNameRect = new Rect(x, y, w, btnH);
            y += btnH + gap + 2;

            menuButtons.add(new DrawerButton("save", "保存脚本", new Rect(x, y, w, btnH), 0xFF00A8E8, true));
            y += btnH + gap;
            menuButtons.add(new DrawerButton("new", "新建脚本", new Rect(x, y, w, btnH), 0xFF2B313C, true));
            y += btnH + gap;
            menuButtons.add(new DrawerButton("load_toggle", loadListOpen ? "加载脚本 ^" : "加载脚本 v", new Rect(x, y, w, btnH), 0xFF2B313C, true));
            y += btnH + gap;

            if (loadListOpen) {
                for (int i = 0; i < loadScriptNames.size(); i++) {
                    loadScriptRects.add(new Rect(x + 4, y, w - 8, 17));
                    y += 18;
                }
                y += 3;
            }

            int halfW = (w - 4) / 2;
            menuButtons.add(new DrawerButton("undo", "撤销", new Rect(x, y, halfW, btnH), 0xFF2B313C, true));
            menuButtons.add(new DrawerButton("redo", "重做", new Rect(x + halfW + 4, y, halfW, btnH), 0xFF2B313C, true));
            y += btnH + gap + 2;

            gridToggleRect = new Rect(x + w - 34, y, 34, 16);
            y += 22;

            menuButtons.add(new DrawerButton("exit", "退出编辑器", new Rect(x, y, w, btnH), 0xFF334155, true));
        } else {
            boolean isSearch = (activeRailTab == RailTab.SEARCH);
            List<ToolboxPalette.PaletteEntry> entries = isSearch
                    ? cachedSearchEntries
                    : palette.getEntriesForSelectedCategory();
            if (isSearch) {
                searchInputRect = new Rect(RAIL_WIDTH + 8, DRAWER_HEADER_HEIGHT + 6, DRAWER_WIDTH - 17, 20);
                searchClearRect = new Rect(searchInputRect.right() - 16, searchInputRect.y + 2, 14, 16);
            } else {
                searchInputRect = new Rect(0, 0, 0, 0);
                searchClearRect = new Rect(0, 0, 0, 0);
            }
            int listTop = isSearch ? (DRAWER_HEADER_HEIGHT + 34) : (DRAWER_HEADER_HEIGHT + 6);
            varManageButtons.clear();
            int baseMaxInnerW = DRAWER_WIDTH - 16;
            int curOffset = 0;

            for (int i = 0; i < entries.size(); i++) {
                ToolboxPalette.PaletteEntry entry = entries.get(i);
                int maxInnerW = entry.getDynamicVarName() != null ? (baseMaxInnerW - 22) : baseMaxInnerW;
                BlockLayoutEngine.ThreadLayout pt = null;
                List<BlockLayoutEngine.BlockLayout> pbs = null;
                BlockLayoutEngine.ExprLayout pe = null;
                int natW = 100;
                int natH = 21;

                if (entry.getKind() == ToolboxPalette.EntryKind.THREAD_HAT) {
                    pt = layoutEngine.layoutPrototypeThread(entry.getThreadPrototype(), 0, 0, rc);
                    natW = pt.hatHeaderBounds.w;
                    natH = pt.hatCapBounds.h + pt.hatHeaderBounds.h + 3;
                } else if (entry.getKind() == ToolboxPalette.EntryKind.BLOCK) {
                    pbs = layoutEngine.layoutPrototypeBlock(entry.getBlockPrototype(), 0, 0, rc);
                    if (!pbs.isEmpty()) {
                        BlockLayoutEngine.BlockLayout root = pbs.get(0);
                        natW = root.totalBounds.w;
                        natH = root.totalBounds.h + (root.block.isTerminator() ? 0 : 3);
                    }
                } else if (entry.getKind() == ToolboxPalette.EntryKind.EXPR) {
                    pe = layoutEngine.layoutPrototypeExpr(entry.getExprPrototype(), 0, 0, rc);
                    natW = pe.bounds.w;
                    natH = pe.bounds.h;
                }

                float scale = natW > maxInnerW ? Math.max(0.55f, (float) maxInnerW / (float) natW) : 1.0f;
                int dispW = Math.min(maxInnerW, Math.round(natW * scale));
                int dispH = Math.max(15, Math.round(natH * scale));
                int iy = listTop + curOffset - palette.getScrollOffset();

                int entryX = entry.getDynamicVarName() != null ? (RAIL_WIDTH + 28) : (RAIL_WIDTH + 8);
                paletteButtons.add(new PaletteButton(
                        entry,
                        new Rect(entryX, iy, dispW, dispH),
                        pt,
                        pbs,
                        pe,
                        natW,
                        scale
                ));
                if (entry.getDynamicVarName() != null) {
                    int btnX = RAIL_WIDTH + 8;
                    int btnY = iy + Math.max(0, (dispH - 16) / 2);
                    varManageButtons.add(new VarManageButton(
                            entry.getDynamicVarName(),
                            entry.isDynamicVarIsList(),
                            new Rect(btnX, btnY, 16, 16)
                    ));
                }
                curOffset += dispH + PALETTE_ITEM_GAP;
            }
            totalPaletteContentHeight = curOffset;

            if (isVarOrListTab()) {
                int fy = screenHeight - DRAWER_ADD_FOOTER_HEIGHT;
                int btnW = DRAWER_WIDTH - 24;
                int btnH = 20;
                addVariableButtonRect = new Rect(RAIL_WIDTH + 12, fy + (DRAWER_ADD_FOOTER_HEIGHT - btnH) / 2, btnW, btnH);
            } else if (activeRailTab == RailTab.CUSTOM) {
                varManageButtons.clear();
                int fy = screenHeight - DRAWER_ADD_FOOTER_HEIGHT;
                int btnW = DRAWER_WIDTH - 24;
                int btnH = 20;
                createCustomButtonRect = new Rect(RAIL_WIDTH + 12, fy + (DRAWER_ADD_FOOTER_HEIGHT - btnH) / 2, btnW, btnH);
            } else {
                varManageButtons.clear();
            }
        }

        // 4. Floating bottom-right zoom pill
        int zy = screenHeight - 26;
        int zx = screenWidth - 10;
        int fitW = Math.max(30, rc.measureTextWidth("适应") + 10);
        int plusW = 18;
        int pctW = Math.max(36, rc.measureTextWidth("100%") + 10);
        int minusW = 18;
        zoomFitRect = new Rect(zx - fitW, zy, fitW, 18);
        zoomInRect = new Rect(zoomFitRect.x - plusW - 2, zy, plusW, 18);
        zoomLabelRect = new Rect(zoomInRect.x - pctW - 2, zy, pctW, 18);
        zoomOutRect = new Rect(zoomLabelRect.x - minusW - 2, zy, minusW, 18);

        // 5. Floating duplicate quick-action buttons next to selected block or expression
        updateDuplicateButtonHitboxes();
    }

    private void updateDuplicateButtonHitboxes() {
        dupSingleButtonRect = new Rect(0, 0, 0, 0);
        dupStackButtonRect = new Rect(0, 0, 0, 0);
        if (lastLayout == null || dragActivated || inlineEditor.isActive() || activeQuickFixIssue != null) {
            return;
        }
        int canvasX = getCanvasLeft();
        Rect targetWorld = null;
        boolean hasStackOption = false;

        if (selectedBlock != null) {
            targetWorld = findBlockHeaderBounds(selectedBlock);
            hasStackOption = selectedParentList != null && selectedIndexInParent >= 0
                    && selectedIndexInParent < selectedParentList.size();
        } else if (selectedFloatingExpr != null) {
            for (BlockLayoutEngine.FloatingExprLayout fel : lastLayout.floatingExprs) {
                if (fel.floatingExpr == selectedFloatingExpr && fel.exprLayout != null) {
                    targetWorld = fel.exprLayout.bounds;
                    break;
                }
            }
        }
        if (targetWorld == null) {
            return;
        }
        int sx = (int) Math.round(viewport.worldToScreenX(targetWorld.x, canvasX));
        int sy = (int) Math.round(viewport.worldToScreenY(targetWorld.y, 0))
                + (Math.max(18, Math.round(targetWorld.h * viewport.getZoom())) - 18) / 2;

        if (hasStackOption) {
            if (sx - 44 >= canvasX + 2) {
                dupSingleButtonRect = new Rect(sx - 44, sy, 18, 18);
                dupStackButtonRect = new Rect(sx - 22, sy, 18, 18);
            } else {
                int bx = Math.max(canvasX + 4, sx);
                int by = Math.max(6, Math.round((float) viewport.worldToScreenY(targetWorld.y, 0)) - 22);
                dupSingleButtonRect = new Rect(bx, by, 18, 18);
                dupStackButtonRect = new Rect(bx + 22, by, 18, 18);
            }
        } else {
            if (sx - 22 >= canvasX + 2) {
                dupSingleButtonRect = new Rect(sx - 22, sy, 18, 18);
            } else {
                int bx = Math.max(canvasX + 4, sx);
                int by = Math.max(6, Math.round((float) viewport.worldToScreenY(targetWorld.y, 0)) - 22);
                dupSingleButtonRect = new Rect(bx, by, 18, 18);
            }
        }
    }

    private Rect findBlockHeaderBounds(EditorBlock target) {
        for (BlockLayoutEngine.ThreadLayout tl : lastLayout.threads) {
            for (BlockLayoutEngine.BlockLayout bl : tl.blocks) {
                if (bl.block == target) {
                    return bl.headerBounds;
                }
            }
        }
        for (BlockLayoutEngine.FloatingStackLayout fl : lastLayout.floatingStacks) {
            for (BlockLayoutEngine.BlockLayout bl : fl.blocks) {
                if (bl.block == target) {
                    return bl.headerBounds;
                }
            }
        }
        return null;
    }

    private void playSound(UiSoundEvent sound) {
        if (host != null && sound != null) {
            host.playUiSound(sound);
        }
    }

    private Rect worldToScreenRect(Rect world) {
        int canvasX = getCanvasLeft();
        int sx = (int) Math.round(viewport.worldToScreenX(world.x, canvasX));
        int sy = (int) Math.round(viewport.worldToScreenY(world.y, 0));
        int sw = Math.max(24, Math.round(world.w * viewport.getZoom()));
        int sh = Math.max(16, Math.round(world.h * viewport.getZoom()));
        return new Rect(sx, sy, sw, sh);
    }

    private static double distanceToRect(double px, double py, Rect r) {
        double dx = 0.0;
        if (px < r.x) dx = r.x - px;
        else if (px > r.right()) dx = px - r.right();

        double dy = 0.0;
        if (py < r.y) dy = r.y - py;
        else if (py > r.bottom()) dy = py - r.bottom();

        return Math.hypot(dx, dy);
    }

    private void setStatus(String text, int color) {
        this.statusText = text == null ? "" : text;
        this.statusColor = color;
        this.statusSetTimeMs = this.statusText.isEmpty() ? 0L : System.currentTimeMillis();
    }

    // Observability & test helpers

    public Rect getRailTabRect(RailTab tab) {
        for (RailButton rb : railButtons) {
            if (rb.tab == tab) {
                return rb.bounds;
            }
        }
        return null;
    }

    public Rect getPaletteEntryRect(int index) {
        if (index < 0 || index >= paletteButtons.size()) {
            return null;
        }
        return paletteButtons.get(index).bounds;
    }

    public Rect getAddVariableButtonRect() {
        return addVariableButtonRect;
    }

    public boolean isCreatingVariable() {
        return creatingVarActive;
    }

    public void openVariableManageDialog(String varName, boolean isList) {
        if (varName == null || varName.trim().isEmpty()) {
            return;
        }
        this.activeVarDialogName = varName;
        this.activeVarDialogIsList = isList;
        playSound(UiSoundEvent.BUTTON_CLICK);
    }

    public void renameVariableGlobally(String oldName, String rawNewName) {
        if (document == null || oldName == null || oldName.trim().isEmpty()) {
            return;
        }
        String newName = rawNewName == null ? "" : rawNewName.trim().replace(' ', '_');
        if (newName.isEmpty() || newName.equals(oldName)) {
            return;
        }
        if (document.hasVariable(newName)) {
            playSound(UiSoundEvent.ERROR_BEEP);
            setStatus("已存在: " + newName, 0xFFFACC15);
            return;
        }
        undoRedo.pushSnapshot(document);
        List<VariableDef> vars = document.getVariables();
        for (int i = 0; i < vars.size(); i++) {
            VariableDef v = vars.get(i);
            if (oldName.equals(v.getName())) {
                vars.set(i, new VariableDef(newName, v.getType(), v.getInitialValue()));
            }
        }
        for (EditorThread thread : document.getThreads()) {
            renameVarInBlocks(thread.getBody(), oldName, newName);
        }
        for (FloatingStack stack : document.getFloatingStacks()) {
            renameVarInBlocks(stack.getBlocks(), oldName, newName);
        }
        for (FloatingExpr fe : document.getFloatingExprs()) {
            renameVarInExpr(fe.getExpr(), oldName, newName);
        }
        rewriteCustomBlockDefinitions(oldName, newName, false);
        syncPaletteWithDocument();
        revalidateDocument();
        playSound(UiSoundEvent.SNAP_BLOCK);
        setStatus("已重命名 " + oldName + " -> " + newName, 0xFF4ADE80);
    }

    public void deleteVariableGlobally(String varName) {
        if (document == null || varName == null || varName.trim().isEmpty()) {
            return;
        }
        undoRedo.pushSnapshot(document);
        for (Iterator<VariableDef> it = document.getVariables().iterator(); it.hasNext(); ) {
            if (varName.equals(it.next().getName())) {
                it.remove();
            }
        }
        for (EditorThread thread : document.getThreads()) {
            clearVarInBlocks(thread.getBody(), varName);
        }
        for (FloatingStack stack : document.getFloatingStacks()) {
            clearVarInBlocks(stack.getBlocks(), varName);
        }
        for (Iterator<FloatingExpr> it = document.getFloatingExprs().iterator(); it.hasNext(); ) {
            FloatingExpr fe = it.next();
            EditorExpr root = fe.getExpr();
            if (root != null && root.getOp() == ExprOp.GET_VAR && varName.equals(root.getName())) {
                if (selectedFloatingExpr == fe) {
                    clearSelection();
                }
                it.remove();
            } else {
                clearVarInExpr(root, varName);
            }
        }
        rewriteCustomBlockDefinitions(varName, "", true);
        syncPaletteWithDocument();
        revalidateDocument();
        playSound(UiSoundEvent.DELETE_BLOCK);
        setStatus("已删除变量 " + varName, 0xFFFACC15);
    }

    private void rewriteCustomBlockDefinitions(String targetVar, String newName, boolean deleteMode) {
        for (EditorCustomDef ed : document.getCustomDefs()) {
            if (deleteMode) {
                clearVarInBlocks(ed.getBody(), targetVar);
            } else {
                renameVarInBlocks(ed.getBody(), targetVar, newName);
            }
        }
        List<CustomBlockDef> customs = document.getCustomBlocks();
        for (int i = 0; i < customs.size(); i++) {
            CustomBlockDef def = customs.get(i);
            List<EditorBlock> editableBody = new ArrayList<EditorBlock>(def.getBody().size());
            for (BlockNode node : def.getBody()) {
                editableBody.add(EditorBlock.fromBlockNode(node));
            }
            if (deleteMode) {
                clearVarInBlocks(editableBody, targetVar);
            } else {
                renameVarInBlocks(editableBody, targetVar, newName);
            }
            List<BlockNode> updatedBody = new ArrayList<BlockNode>(editableBody.size());
            for (EditorBlock eb : editableBody) {
                updatedBody.add(eb.toBlockNode());
            }
            CustomBlockDef updated = new CustomBlockDef(
                    def.getName(),
                    def.getParams(),
                    def.getSignatureParts(),
                    updatedBody,
                    def.getCanvasX(),
                    def.getCanvasY(),
                    def.hasCanvasPos()
            );
            customs.set(i, updated);
        }
    }

    private static void renameVarInBlocks(List<EditorBlock> blocks, String oldName, String newName) {
        if (blocks == null) {
            return;
        }
        for (EditorBlock b : blocks) {
            if (b.getOp() != BlockOp.FOR && oldName.equals(b.getVarName())) {
                b.setVarName(newName);
            }
            renameVarInExpr(b.getCondition(), oldName, newName);
            renameVarInExpr(b.getCountExpr(), oldName, newName);
            renameVarInExpr(b.getFromExpr(), oldName, newName);
            renameVarInExpr(b.getToExpr(), oldName, newName);
            renameVarInExpr(b.getStepExpr(), oldName, newName);
            renameVarInExpr(b.getTicksExpr(), oldName, newName);
            renameVarInExpr(b.getValueExpr(), oldName, newName);
            renameVarInExpr(b.getIndexExpr(), oldName, newName);
            renameVarInExpr(b.getItemIdExpr(), oldName, newName);
            renameVarInExpr(b.getSlotExpr(), oldName, newName);
            renameVarInExpr(b.getYawExpr(), oldName, newName);
            renameVarInExpr(b.getPitchExpr(), oldName, newName);
            renameVarInExpr(b.getDurationTicksExpr(), oldName, newName);
            for (EditorExpr arg : b.getArgs()) {
                renameVarInExpr(arg, oldName, newName);
            }
            renameVarInBlocks(b.getDoBlocks(), oldName, newName);
            renameVarInBlocks(b.getElseBlocks(), oldName, newName);
        }
    }

    private static void renameVarInExpr(EditorExpr expr, String oldName, String newName) {
        if (expr == null) {
            return;
        }
        if (expr.getOp() == ExprOp.GET_VAR && oldName.equals(expr.getName())) {
            expr.setName(newName);
        }
        renameVarInExpr(expr.getLeft(), oldName, newName);
        renameVarInExpr(expr.getRight(), oldName, newName);
        renameVarInExpr(expr.getXExpr(), oldName, newName);
        renameVarInExpr(expr.getYExpr(), oldName, newName);
        renameVarInExpr(expr.getZExpr(), oldName, newName);
        renameVarInExpr(expr.getIndexExpr(), oldName, newName);
        renameVarInExpr(expr.getItemIdExpr(), oldName, newName);
        renameVarInExpr(expr.getMaxDistanceExpr(), oldName, newName);
        for (EditorExpr p : expr.getParts()) {
            renameVarInExpr(p, oldName, newName);
        }
    }

    private static void clearVarInBlocks(List<EditorBlock> blocks, String varName) {
        if (blocks == null) {
            return;
        }
        for (EditorBlock b : blocks) {
            if (b.getOp() != BlockOp.FOR && varName.equals(b.getVarName())) {
                b.setVarName("");
            }
            if (isMatchingGetVar(b.getCondition(), varName)) b.setCondition(null);
            else clearVarInExpr(b.getCondition(), varName);
            if (isMatchingGetVar(b.getCountExpr(), varName)) b.setCountExpr(null);
            else clearVarInExpr(b.getCountExpr(), varName);
            if (isMatchingGetVar(b.getFromExpr(), varName)) b.setFromExpr(null);
            else clearVarInExpr(b.getFromExpr(), varName);
            if (isMatchingGetVar(b.getToExpr(), varName)) b.setToExpr(null);
            else clearVarInExpr(b.getToExpr(), varName);
            if (isMatchingGetVar(b.getStepExpr(), varName)) b.setStepExpr(null);
            else clearVarInExpr(b.getStepExpr(), varName);
            if (isMatchingGetVar(b.getTicksExpr(), varName)) b.setTicksExpr(null);
            else clearVarInExpr(b.getTicksExpr(), varName);
            if (isMatchingGetVar(b.getValueExpr(), varName)) b.setValueExpr(null);
            else clearVarInExpr(b.getValueExpr(), varName);
            if (isMatchingGetVar(b.getIndexExpr(), varName)) b.setIndexExpr(null);
            else clearVarInExpr(b.getIndexExpr(), varName);
            if (isMatchingGetVar(b.getItemIdExpr(), varName)) b.setItemIdExpr(null);
            else clearVarInExpr(b.getItemIdExpr(), varName);
            if (isMatchingGetVar(b.getSlotExpr(), varName)) b.setSlotExpr(null);
            else clearVarInExpr(b.getSlotExpr(), varName);
            if (isMatchingGetVar(b.getYawExpr(), varName)) b.setYawExpr(null);
            else clearVarInExpr(b.getYawExpr(), varName);
            if (isMatchingGetVar(b.getPitchExpr(), varName)) b.setPitchExpr(null);
            else clearVarInExpr(b.getPitchExpr(), varName);
            if (isMatchingGetVar(b.getDurationTicksExpr(), varName)) b.setDurationTicksExpr(null);
            else clearVarInExpr(b.getDurationTicksExpr(), varName);

            List<EditorExpr> args = b.getArgs();
            for (int i = 0; i < args.size(); i++) {
                EditorExpr arg = args.get(i);
                if (isMatchingGetVar(arg, varName)) {
                    args.set(i, null);
                } else {
                    clearVarInExpr(arg, varName);
                }
            }
            clearVarInBlocks(b.getDoBlocks(), varName);
            clearVarInBlocks(b.getElseBlocks(), varName);
        }
    }

    private static void clearVarInExpr(EditorExpr expr, String varName) {
        if (expr == null) {
            return;
        }
        if (isMatchingGetVar(expr.getLeft(), varName)) expr.setLeft(null);
        else clearVarInExpr(expr.getLeft(), varName);
        if (isMatchingGetVar(expr.getRight(), varName)) expr.setRight(null);
        else clearVarInExpr(expr.getRight(), varName);
        if (isMatchingGetVar(expr.getXExpr(), varName)) expr.setXExpr(null);
        else clearVarInExpr(expr.getXExpr(), varName);
        if (isMatchingGetVar(expr.getYExpr(), varName)) expr.setYExpr(null);
        else clearVarInExpr(expr.getYExpr(), varName);
        if (isMatchingGetVar(expr.getZExpr(), varName)) expr.setZExpr(null);
        else clearVarInExpr(expr.getZExpr(), varName);
        if (isMatchingGetVar(expr.getIndexExpr(), varName)) expr.setIndexExpr(null);
        else clearVarInExpr(expr.getIndexExpr(), varName);
        if (isMatchingGetVar(expr.getItemIdExpr(), varName)) expr.setItemIdExpr(null);
        else clearVarInExpr(expr.getItemIdExpr(), varName);
        if (isMatchingGetVar(expr.getMaxDistanceExpr(), varName)) expr.setMaxDistanceExpr(null);
        else clearVarInExpr(expr.getMaxDistanceExpr(), varName);
        List<EditorExpr> parts = expr.getParts();
        for (int i = 0; i < parts.size(); i++) {
            EditorExpr p = parts.get(i);
            if (isMatchingGetVar(p, varName)) {
                parts.set(i, null);
            } else {
                clearVarInExpr(p, varName);
            }
        }
    }

    private static boolean isMatchingGetVar(EditorExpr expr, String varName) {
        return expr != null && expr.getOp() == ExprOp.GET_VAR && varName.equals(expr.getName());
    }

    private void rebuildVarDialogLayout(IRenderContext rc) {
        if (activeVarDialogName == null) {
            varDialogRect = new Rect(0, 0, 0, 0);
            varDialogRenameRect = new Rect(0, 0, 0, 0);
            varDialogDeleteRect = new Rect(0, 0, 0, 0);
            varDialogCancelRect = new Rect(0, 0, 0, 0);
            return;
        }
        int dw = 200;
        int dh = 86;
        int dx = Math.max(RAIL_WIDTH + 8, (screenWidth - dw) / 2);
        int dy = Math.max(20, (screenHeight - dh) / 2);
        varDialogRect = new Rect(dx, dy, dw, dh);
        int btnW = 54;
        int btnY = dy + dh - 26;
        varDialogRenameRect = new Rect(dx + 12, btnY, btnW, 18);
        varDialogDeleteRect = new Rect(dx + 73, btnY, btnW, 18);
        varDialogCancelRect = new Rect(dx + 134, btnY, btnW, 18);
    }

    private void renderVarManageDialog(IRenderContext rc, int mouseX, int mouseY) {
        rc.nextLayer();
        rc.fillRect(varDialogRect.x, varDialogRect.y, varDialogRect.w, varDialogRect.h, 0xF0171A21);
        rc.nextLayer();
        rc.drawBorder(varDialogRect.x, varDialogRect.y, varDialogRect.w, varDialogRect.h, 0xFF38BDF8, 1);
        String header = (activeVarDialogIsList ? "管理列表: " : "管理变量: ") + activeVarDialogName;
        rc.drawText(header, varDialogRect.x + 12, varDialogRect.y + 10, 0xFFFFFFFF, false);
        String hint = "可全局重命名或清除引用";
        rc.drawText(hint, varDialogRect.x + 12, varDialogRect.y + 28, 0xFF94A3B8, false);

        BlockShapeRenderer.drawTactileButton(rc, varDialogRenameRect.x, varDialogRenameRect.y,
                varDialogRenameRect.w, varDialogRenameRect.h, "重命名",
                varDialogRenameRect.contains(mouseX, mouseY) ? 0xFF2563EB : 0xFF1D4ED8,
                0xFFFFFFFF, false, varDialogRenameRect.contains(mouseX, mouseY));
        BlockShapeRenderer.drawTactileButton(rc, varDialogDeleteRect.x, varDialogDeleteRect.y,
                varDialogDeleteRect.w, varDialogDeleteRect.h, "删除",
                varDialogDeleteRect.contains(mouseX, mouseY) ? 0xFFDC2626 : 0xFF991B1B,
                0xFFFFFFFF, false, varDialogDeleteRect.contains(mouseX, mouseY));
        BlockShapeRenderer.drawTactileButton(rc, varDialogCancelRect.x, varDialogCancelRect.y,
                varDialogCancelRect.w, varDialogCancelRect.h, "取消",
                varDialogCancelRect.contains(mouseX, mouseY) ? 0xFF334155 : 0xFF252A33,
                0xFFE2E8F0, false, varDialogCancelRect.contains(mouseX, mouseY));
    }

    public String getActiveVarDialogName() {
        return activeVarDialogName;
    }

    public Rect getVarManageButtonRect(String varName) {
        for (VarManageButton vmb : varManageButtons) {
            if (vmb.varName.equals(varName)) {
                return vmb.bounds;
            }
        }
        return null;
    }

    public Rect getDupSingleButtonRect() {
        return dupSingleButtonRect;
    }

    public Rect getDupStackButtonRect() {
        return dupStackButtonRect;
    }

    public boolean isDrawerAutoCollapsedByDrag() {
        return drawerAutoCollapsedByDrag;
    }

    public void setAltHeld(boolean altHeld) {
        this.altHeld = altHeld;
    }

    public EditorDocument getDocument() {
        return document;
    }

    public CanvasViewport getViewport() {
        return viewport;
    }

    public ToolboxPalette getPalette() {
        return palette;
    }

    public InlineTextEditor getInlineEditor() {
        return inlineEditor;
    }

    public UndoRedoStack getUndoRedo() {
        return undoRedo;
    }

    public BlockLayoutEngine.LayoutSnapshot getLastLayout() {
        return lastLayout;
    }

    public PreflightReport getLastValidationReport() {
        return lastValidationReport;
    }

    public ValidationIssue getActiveQuickFixIssue() {
        return activeQuickFixIssue;
    }

    public RailTab getActiveRailTab() {
        return activeRailTab;
    }

    public boolean isDrawerOpen() {
        return drawerOpen;
    }

    private void setDrawerOpenPreservingCanvas(boolean open) {
        if (this.drawerOpen == open) {
            return;
        }
        int oldLeft = getCanvasLeft();
        this.drawerOpen = open;
        int newLeft = getCanvasLeft();
        viewport.panByScreenDelta(oldLeft - newLeft, 0);
    }

    public void setDrawerOpen(boolean drawerOpen) {
        setDrawerOpenPreservingCanvas(drawerOpen);
    }

    public boolean isGridVisible() {
        return showGrid;
    }

    public void setGridVisible(boolean showGrid) {
        this.showGrid = showGrid;
    }

    public ToolboxPalette.PaletteEntry getHoveredPaletteEntry() {
        return hoveredPaletteEntry;
    }

    public String getHoveredTooltipTitle() {
        return hoveredTooltipTitle;
    }

    public String getHoveredTooltipDescription() {
        return hoveredTooltipDescription;
    }

    public String getStatusText() {
        return statusText;
    }

    public boolean isDropdownOpen() {
        return (activeDropdownExpr != null || activeDropdownBlock != null || activeDropdownThread != null)
                && activeDropdownSlotIndex >= 0
                && !activeDropdownOptions.isEmpty();
    }

    public boolean isKeyCaptureActive() {
        return (activeKeyCaptureBlock != null || activeKeyCaptureExpr != null || activeKeyCaptureThread != null)
                && activeKeyCaptureSlotIndex >= 0;
    }

    private boolean matchesActiveKeyCapture(ParamSlot slot) {
        if (slot == null || slot.getSlotIndexInOwner() != activeKeyCaptureSlotIndex) {
            return false;
        }
        if (activeKeyCaptureExpr != null) {
            return slot.getParentExpr() == activeKeyCaptureExpr;
        }
        if (activeKeyCaptureBlock != null) {
            return slot.getParentExpr() == null && slot.getOwnerBlock() == activeKeyCaptureBlock;
        }
        return activeKeyCaptureThread != null
                && slot.getParentExpr() == null
                && slot.getOwnerBlock() == null
                && slot.getOwnerThread() == activeKeyCaptureThread;
    }

    private void beginKeyCapture(ParamSlot slot) {
        closeDropdown();
        cancelInlineAndVarCreation();
        activeKeyCaptureExpr = slot.getParentExpr();
        activeKeyCaptureBlock = slot.getParentExpr() == null ? slot.getOwnerBlock() : null;
        activeKeyCaptureThread = (slot.getParentExpr() == null && slot.getOwnerBlock() == null) ? slot.getOwnerThread() : null;
        activeKeyCaptureSlotIndex = slot.getSlotIndexInOwner();
        keyCaptureHeldTokens.clear();
        keyCaptureChordTokens.clear();
        activeKeyCaptureScreenRect = worldToScreenRect(slot.getBounds());
    }

    public void cancelKeyCapture() {
        activeKeyCaptureThread = null;
        activeKeyCaptureBlock = null;
        activeKeyCaptureExpr = null;
        activeKeyCaptureSlotIndex = -1;
        keyCaptureHeldTokens.clear();
        keyCaptureChordTokens.clear();
        activeKeyCaptureScreenRect = new Rect(0, 0, 0, 0);
    }

    private ParamSlot findActiveKeyCaptureSlot() {
        if (!isKeyCaptureActive() || lastLayout == null) {
            return null;
        }
        for (ParamSlot s : lastLayout.allParamSlots) {
            if (s.getKind() == ParamSlot.ParamKind.KEY_CAPTURE && matchesActiveKeyCapture(s)) {
                return s;
            }
        }
        return null;
    }

    // --- Exit confirmation modal dialog & dirty tracking ---

    private String snapshotCurrentDocument() {
        if (document == null) {
            return "";
        }
        try {
            return IrSerializer.serialize(document.toScriptIr());
        } catch (Throwable ignored) {
            return "";
        }
    }

    private void markDocumentClean() {
        this.cleanDocumentSnapshot = snapshotCurrentDocument();
    }

    public boolean hasUnsavedChanges() {
        return document != null && !snapshotCurrentDocument().equals(cleanDocumentSnapshot);
    }

    private void requestExitEditor() {
        if (!hasUnsavedChanges()) {
            closeDropdown();
            cancelInlineAndVarCreation();
            closeQuickFix();
            if (host != null) {
                host.closeEditor();
            }
            return;
        }
        openExitConfirmDialog();
    }

    private void openExitConfirmDialog() {
        closeDropdown();
        cancelInlineAndVarCreation();
        closeQuickFix();
        exitConfirmDialogOpen = true;
        playSound(UiSoundEvent.BUTTON_CLICK);
    }

    private void rebuildExitDialogLayout() {
        if (!exitConfirmDialogOpen) {
            exitDialogRect = new Rect(0, 0, 0, 0);
            exitDialogSaveRect = new Rect(0, 0, 0, 0);
            exitDialogDiscardRect = new Rect(0, 0, 0, 0);
            exitDialogCancelRect = new Rect(0, 0, 0, 0);
            return;
        }
        int dw = 240;
        int dh = 96;
        int dx = Math.max(8, (screenWidth - dw) / 2);
        int dy = Math.max(20, (screenHeight - dh) / 2);
        exitDialogRect = new Rect(dx, dy, dw, dh);
        int btnY = dy + dh - 28;
        exitDialogSaveRect = new Rect(dx + 13, btnY, 66, 20);
        exitDialogDiscardRect = new Rect(dx + 87, btnY, 66, 20);
        exitDialogCancelRect = new Rect(dx + 161, btnY, 66, 20);
    }

    private void renderExitConfirmDialog(IRenderContext rc, int mouseX, int mouseY) {
        Rect r = exitDialogRect;
        rc.nextLayer();
        rc.fillRect(0, 0, screenWidth, screenHeight, 0x88000000);
        rc.fillRect(r.x + 1, r.y + 1, Math.max(0, r.w - 2), Math.max(0, r.h - 2), 0xF4171A21);
        rc.nextLayer();
        rc.drawBorder(r.x, r.y, r.w, r.h, 0xFF38BDF8, 1);
        rc.drawText("是否保存当前脚本？", r.x + 14, r.y + 12, 0xFFFFFFFF, true);
        String sub = "脚本: " + (document != null ? document.getScriptName() : "");
        rc.drawText(sub, r.x + 14, r.y + 32, 0xFF94A3B8, false);

        boolean saveHover = exitDialogSaveRect.contains(mouseX, mouseY);
        boolean discardHover = exitDialogDiscardRect.contains(mouseX, mouseY);
        boolean cancelHover = exitDialogCancelRect.contains(mouseX, mouseY);
        BlockShapeRenderer.drawTactileButton(rc, exitDialogSaveRect.x, exitDialogSaveRect.y,
                exitDialogSaveRect.w, exitDialogSaveRect.h, "保存",
                saveHover ? 0xFF38BDF8 : 0xFF00A8E8, 0xFFFFFFFF, false, saveHover);
        BlockShapeRenderer.drawTactileButton(rc, exitDialogDiscardRect.x, exitDialogDiscardRect.y,
                exitDialogDiscardRect.w, exitDialogDiscardRect.h, "不保存",
                discardHover ? 0xFFDC2626 : 0xFF991B1B, 0xFFFFFFFF, false, discardHover);
        BlockShapeRenderer.drawTactileButton(rc, exitDialogCancelRect.x, exitDialogCancelRect.y,
                exitDialogCancelRect.w, exitDialogCancelRect.h, "取消",
                cancelHover ? 0xFF334155 : 0xFF252A33, 0xFFE2E8F0, false, cancelHover);
    }

    public boolean isExitConfirmDialogOpen() {
        return exitConfirmDialogOpen;
    }

    public Rect getExitDialogSaveRect() {
        return exitDialogSaveRect;
    }

    public Rect getExitDialogDiscardRect() {
        return exitDialogDiscardRect;
    }

    public Rect getExitDialogCancelRect() {
        return exitDialogCancelRect;
    }

    // --- Game ID Chinese autocomplete popup ---

    public boolean isSuggestPopupOpen() {
        return inlineEditor.isActive() && activeSuggestCategory != GameIdCategory.NONE && !activeSuggestions.isEmpty();
    }

    public List<GameIdSuggestion> getActiveSuggestions() {
        return activeSuggestions;
    }

    public Rect getSuggestMenuRect() {
        return suggestMenuRect;
    }

    public int getActiveSuggestHighlight() {
        return activeSuggestHighlight;
    }

    public int getActiveSuggestScroll() {
        return activeSuggestScroll;
    }

    private void clearSuggestPopup() {
        activeSuggestCategory = GameIdCategory.NONE;
        activeSuggestions = Collections.emptyList();
        activeCommandAssist = CommandAssistResult.EMPTY;
        activeSuggestScroll = 0;
        activeSuggestHighlight = 0;
        suggestUserNavigated = false;
        suggestDraggingThumb = false;
        suggestThumbDragOffsetY = 0;
        suggestMenuRect = new Rect(0, 0, 0, 0);
        suggestScrollbarTrackRect = new Rect(0, 0, 0, 0);
        suggestScrollbarThumbRect = new Rect(0, 0, 0, 0);
    }

    public CommandAssistResult getActiveCommandAssist() {
        return activeCommandAssist;
    }

    public String getSearchQuery() {
        return searchQuery;
    }

    public boolean isSearchInputFocused() {
        return searchInputFocused;
    }

    public Rect getSearchInputRect() {
        return searchInputRect;
    }

    public int getSearchResultCount() {
        return cachedSearchEntries.size();
    }

    private void refreshSearchResults() {
        cachedSearchEntries = palette.searchEntries(searchQuery);
        palette.scrollByContentHeight(-palette.getScrollOffset(), 1, 1000);
    }

    private void refreshSuggestions() {
        if (host == null || !inlineEditor.isActive() || activeSuggestCategory == GameIdCategory.NONE) {
            activeSuggestions = Collections.emptyList();
            activeCommandAssist = CommandAssistResult.EMPTY;
            return;
        }
        if (activeSuggestCategory == GameIdCategory.COMMAND) {
            CommandAssistResult res = host.inspectCommand(inlineEditor.getText(), inlineEditor.getCursor());
            activeCommandAssist = res == null ? CommandAssistResult.EMPTY : res;
            List<GameIdSuggestion> mapped = new ArrayList<GameIdSuggestion>(activeCommandAssist.suggestions.size());
            for (CommandAssistResult.Suggestion cs : activeCommandAssist.suggestions) {
                mapped.add(new GameIdSuggestion(cs.text, cs.tooltip.isEmpty() ? cs.text : cs.tooltip, ""));
            }
            activeSuggestions = mapped;
            activeSuggestScroll = 0;
            activeSuggestHighlight = 0;
            suggestUserNavigated = false;
            return;
        }
        activeCommandAssist = CommandAssistResult.EMPTY;
        List<GameIdSuggestion> results = host.suggestGameIds(activeSuggestCategory, inlineEditor.getText(), SUGGEST_MAX_RESULTS);
        activeSuggestions = results == null ? Collections.<GameIdSuggestion>emptyList() : results;
        activeSuggestScroll = 0;
        activeSuggestHighlight = 0;
        suggestUserNavigated = false;
    }

    private void commitSuggestionAt(int index) {
        if (index < 0 || index >= activeSuggestions.size()) {
            return;
        }
        if (activeSuggestCategory == GameIdCategory.COMMAND) {
            if (index < activeCommandAssist.suggestions.size()) {
                CommandAssistResult.Suggestion cs = activeCommandAssist.suggestions.get(index);
                inlineEditor.replaceRange(cs.replaceStart, cs.replaceEnd, cs.text);
                if (liveEditTargetExpr != null && liveEditTargetExpr.getOp() == ExprOp.CONST_STRING) {
                    liveEditTargetExpr.setStringValue(inlineEditor.getText());
                }
                refreshSuggestions();
                playSound(UiSoundEvent.BUTTON_CLICK);
            }
            return;
        }
        GameIdSuggestion chosen = activeSuggestions.get(index);
        clearSuggestPopup();
        inlineEditor.replaceAllText(chosen.id);
        inlineEditor.tryCommit();
        clearLiveEditTarget();
        playSound(UiSoundEvent.BUTTON_CLICK);
    }

    private void renderCommandAssistBar(IRenderContext rc) {
        boolean hasErr = activeCommandAssist.hasError();
        String msg = hasErr ? activeCommandAssist.errorMessage : activeCommandAssist.usageHint;
        if (msg == null || msg.isEmpty()) {
            return;
        }
        Rect anchor = inlineEditor.getScreenBounds();
        if (anchor == null) {
            return;
        }
        int barH = 16;
        int padX = 6;
        int barW = Math.min(screenWidth - 16, Math.max(80, rc.measureTextWidth(msg) + padX * 2));
        int bx = anchor.x;
        if (bx + barW > screenWidth - 6) {
            bx = Math.max(6, screenWidth - barW - 6);
        }
        int by;
        if (isSuggestPopupOpen() && suggestMenuRect.h > 0) {
            by = suggestMenuRect.bottom() + 2;
            if (by + barH > screenHeight - 4) {
                by = Math.max(4, anchor.y - barH - 2);
            }
        } else {
            by = anchor.bottom() + 2;
            if (by + barH > screenHeight - 4) {
                by = Math.max(4, anchor.y - barH - 2);
            }
        }
        int bg = hasErr ? 0xEE7F1D1D : 0xEE0F172A;
        int border = hasErr ? 0xFFEF4444 : 0xFF38BDF8;
        int fg = hasErr ? 0xFFFCA5A5 : 0xFFBAE6FD;
        rc.nextLayer();
        rc.fillRect(bx, by, barW, barH, bg);
        rc.nextLayer();
        rc.drawBorder(bx, by, barW, barH, border, 1);
        rc.drawText(msg, bx + padX, BlockShapeRenderer.centerTextY(by, barH, rc), fg, false);
    }

    private static boolean containsNonAscii(String s) {
        if (s == null) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7F) {
                return true;
            }
        }
        return false;
    }

    private void ensureSuggestHighlightVisible() {
        int maxScroll = Math.max(0, activeSuggestions.size() - DROPDOWN_MAX_VISIBLE_ROWS);
        if (activeSuggestHighlight < activeSuggestScroll) {
            activeSuggestScroll = Math.max(0, activeSuggestHighlight);
        } else if (activeSuggestHighlight >= activeSuggestScroll + DROPDOWN_MAX_VISIBLE_ROWS) {
            activeSuggestScroll = Math.min(maxScroll, activeSuggestHighlight - DROPDOWN_MAX_VISIBLE_ROWS + 1);
        }
    }

    private void updateSuggestGeometry(IRenderContext rc) {
        Rect anchor = inlineEditor.getScreenBounds();
        if (anchor == null) {
            suggestMenuRect = new Rect(0, 0, 0, 0);
            return;
        }
        float scale = liveEditCanvasActive ? viewport.getZoom() : 1.0f;
        activeSuggestScale = Math.max(0.05f, scale);
        int total = activeSuggestions.size();
        int visible = Math.min(DROPDOWN_MAX_VISIBLE_ROWS, total);
        boolean hasScroll = total > DROPDOWN_MAX_VISIBLE_ROWS;
        int maxRowW = 0;
        for (GameIdSuggestion s : activeSuggestions) {
            int rowW = 6;
            if (activeSuggestCategory == GameIdCategory.ALL && !s.categoryTag.isEmpty()) {
                rowW += rc.measureTextWidth("[" + s.categoryTag + "] ");
            }
            if (activeSuggestCategory == GameIdCategory.COMMAND) {
                rowW += rc.measureTextWidth(s.id) + 8;
                if (!s.displayName.isEmpty() && !s.displayName.equals(s.id)) {
                    rowW += 6 + rc.measureTextWidth(s.displayName);
                }
            } else {
                rowW += rc.measureTextWidth(s.displayName) + 6 + rc.measureTextWidth(s.id) + 8;
            }
            maxRowW = Math.max(maxRowW, rowW);
        }
        int anchorLogicalW = (int) Math.ceil(anchor.w / activeSuggestScale);
        suggestLogicalW = Math.max(anchorLogicalW, maxRowW + (hasScroll ? DROPDOWN_SCROLLBAR_WIDTH : 0));
        suggestLogicalH = visible * DROPDOWN_ROW_HEIGHT;
        int menuW = Math.max(1, (int) Math.round(suggestLogicalW * activeSuggestScale));
        int menuH = Math.max(1, (int) Math.round(suggestLogicalH * activeSuggestScale));

        int mx = anchor.x;
        if (mx + menuW > screenWidth - 6) {
            mx = Math.max(6, screenWidth - menuW - 6);
        }
        int my = anchor.bottom() + 2;
        if (my + menuH > screenHeight - 6) {
            my = Math.max(6, anchor.y - menuH - 2);
        }
        suggestMenuRect = new Rect(mx, my, menuW, menuH);

        if (hasScroll) {
            int logicalTrackX = suggestLogicalW - DROPDOWN_SCROLLBAR_WIDTH;
            int logicalTrackH = Math.max(1, suggestLogicalH - 2);
            int logicalThumbH = Math.max(12, logicalTrackH * visible / total);
            int maxScroll = Math.max(1, total - visible);
            int logicalThumbY = 1 + (logicalTrackH - logicalThumbH) * activeSuggestScroll / maxScroll;
            suggestScrollbarTrackRect = new Rect(
                    mx + (int) Math.round(logicalTrackX * activeSuggestScale),
                    my + (int) Math.round(activeSuggestScale),
                    Math.max(2, (int) Math.round((DROPDOWN_SCROLLBAR_WIDTH - 1) * activeSuggestScale)),
                    Math.max(1, (int) Math.round(logicalTrackH * activeSuggestScale))
            );
            suggestScrollbarThumbRect = new Rect(
                    mx + (int) Math.round(logicalTrackX * activeSuggestScale),
                    my + (int) Math.round(logicalThumbY * activeSuggestScale),
                    Math.max(2, (int) Math.round((DROPDOWN_SCROLLBAR_WIDTH - 1) * activeSuggestScale)),
                    Math.max(4, (int) Math.round(logicalThumbH * activeSuggestScale))
            );
        } else {
            suggestScrollbarTrackRect = new Rect(0, 0, 0, 0);
            suggestScrollbarThumbRect = new Rect(0, 0, 0, 0);
        }
    }

    private void renderActiveSuggestPopup(IRenderContext rc, int mouseX, int mouseY) {
        updateSuggestGeometry(rc);
        if (suggestMenuRect.w <= 0 || suggestMenuRect.h <= 0) {
            return;
        }
        int total = activeSuggestions.size();
        int visible = Math.min(DROPDOWN_MAX_VISIBLE_ROWS, total);
        boolean hasScroll = total > DROPDOWN_MAX_VISIBLE_ROWS;
        Rect mr = suggestMenuRect;
        float scale = activeSuggestScale;
        double localMouseX = (mouseX - mr.x) / scale;
        double localMouseY = (mouseY - mr.y) / scale;
        int logicalTrackX = suggestLogicalW - DROPDOWN_SCROLLBAR_WIDTH;
        int contentW = hasScroll ? logicalTrackX : suggestLogicalW;

        rc.nextLayer();
        rc.pushMatrix();
        rc.translate(mr.x, mr.y);
        rc.scale(scale, scale);

        rc.fillRect(1, 1, Math.max(0, suggestLogicalW - 2), Math.max(0, suggestLogicalH - 2), 0xFF1E2228);

        for (int row = 0; row < visible; row++) {
            int idx = activeSuggestScroll + row;
            if (idx < 0 || idx >= total) {
                break;
            }
            GameIdSuggestion s = activeSuggestions.get(idx);
            int ry = row * DROPDOWN_ROW_HEIGHT;
            boolean hovering = localMouseX >= 0 && localMouseX < contentW
                    && localMouseY >= ry && localMouseY < ry + DROPDOWN_ROW_HEIGHT;
            if (hovering) {
                activeSuggestHighlight = idx;
            }
            boolean highlighted = idx == activeSuggestHighlight;
            if (highlighted) {
                rc.fillRect(1, ry + (row == 0 ? 1 : 0), Math.max(0, contentW - 1),
                        DROPDOWN_ROW_HEIGHT - (row == 0 ? 1 : 0) - (row == visible - 1 ? 1 : 0), 0xFF2B4C6F);
            }
            int cx = 6;
            int ty = BlockShapeRenderer.centerTextY(ry, DROPDOWN_ROW_HEIGHT, rc);
            if (activeSuggestCategory == GameIdCategory.ALL && !s.categoryTag.isEmpty()) {
                String tag = "[" + s.categoryTag + "] ";
                rc.drawText(tag, cx, ty, 0xFF38BDF8, false);
                cx += rc.measureTextWidth(tag);
            }
        // 1. Popup row text rendering polish for command mode (no duplicate "cmd  cmd")
        if (activeSuggestCategory == GameIdCategory.COMMAND) {
            rc.drawText(s.id, cx, ty, highlighted ? 0xFFFFFFFF : 0xFFF8FAFC, false);
            if (!s.displayName.isEmpty() && !s.displayName.equals(s.id)) {
                cx += rc.measureTextWidth(s.id) + 6;
                rc.drawText(s.displayName, cx, ty, highlighted ? 0xFFBAE6FD : 0xFF94A3B8, false);
            }
        } else {
            rc.drawText(s.displayName, cx, ty, highlighted ? 0xFFFFFFFF : 0xFFF8FAFC, false);
            cx += rc.measureTextWidth(s.displayName) + 6;
            rc.drawText(s.id, cx, ty, highlighted ? 0xFFBAE6FD : 0xFF94A3B8, false);
        }
        }

        if (hasScroll) {
            int logicalTrackH = Math.max(1, suggestLogicalH - 2);
            int logicalThumbH = Math.max(12, logicalTrackH * visible / total);
            int maxScroll = Math.max(1, total - visible);
            int logicalThumbY = 1 + (logicalTrackH - logicalThumbH) * activeSuggestScroll / maxScroll;
            rc.fillRect(logicalTrackX, 1, DROPDOWN_SCROLLBAR_WIDTH - 1, logicalTrackH, 0xFF343942);
            boolean thumbActive = suggestDraggingThumb || suggestScrollbarThumbRect.contains(mouseX, mouseY);
            rc.fillRect(logicalTrackX, logicalThumbY, DROPDOWN_SCROLLBAR_WIDTH - 1, logicalThumbH,
                    thumbActive ? 0xFF8B949E : 0xFF68707C);
        }

        rc.nextLayer();
        rc.drawBorder(0, 0, suggestLogicalW, suggestLogicalH, 0xFF3B424D, 1);
        rc.popMatrix();
    }

    private boolean handleSuggestMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        boolean hasScroll = activeSuggestions.size() > DROPDOWN_MAX_VISIBLE_ROWS;
        if (hasScroll && suggestScrollbarTrackRect.contains(mouseX, mouseY)) {
            if (suggestScrollbarThumbRect.contains(mouseX, mouseY)) {
                suggestDraggingThumb = true;
                suggestThumbDragOffsetY = (int) Math.round(mouseY) - suggestScrollbarThumbRect.y;
            } else {
                int maxScroll = Math.max(0, activeSuggestions.size() - DROPDOWN_MAX_VISIBLE_ROWS);
                double rel = (mouseY - suggestScrollbarTrackRect.y) / Math.max(1.0, suggestScrollbarTrackRect.h);
                activeSuggestScroll = Math.max(0, Math.min(maxScroll, (int) Math.round(rel * maxScroll)));
            }
            return true;
        }
        if (suggestMenuRect.contains(mouseX, mouseY)) {
            double localY = (mouseY - suggestMenuRect.y) / Math.max(0.05f, activeSuggestScale);
            int row = (int) (localY / DROPDOWN_ROW_HEIGHT);
            int idx = activeSuggestScroll + row;
            if (idx >= 0 && idx < activeSuggestions.size()) {
                commitSuggestionAt(idx);
            }
            return true;
        }
        return false;
    }

    private void updateSuggestScrollFromThumbDrag(double mouseY) {
        int total = activeSuggestions.size();
        int visible = Math.min(DROPDOWN_MAX_VISIBLE_ROWS, total);
        int maxScroll = Math.max(0, total - visible);
        if (maxScroll <= 0) {
            activeSuggestScroll = 0;
            return;
        }
        int trackH = suggestScrollbarTrackRect.h;
        int thumbH = suggestScrollbarThumbRect.h;
        int travel = Math.max(1, trackH - thumbH);
        int targetY = (int) Math.round(mouseY) - suggestThumbDragOffsetY;
        double ratio = Math.max(0.0, Math.min(1.0, (targetY - suggestScrollbarTrackRect.y) / (double) travel));
        activeSuggestScroll = Math.max(0, Math.min(maxScroll, (int) Math.round(ratio * maxScroll)));
    }

    private boolean matchesActiveDropdown(ParamSlot slot) {
        if (slot == null || slot.getSlotIndexInOwner() != activeDropdownSlotIndex) {
            return false;
        }
        if (activeDropdownExpr != null) {
            return slot.getParentExpr() == activeDropdownExpr;
        }
        if (activeDropdownBlock != null) {
            return slot.getParentExpr() == null && slot.getOwnerBlock() == activeDropdownBlock;
        }
        return activeDropdownThread != null
                && slot.getParentExpr() == null
                && slot.getOwnerBlock() == null
                && slot.getOwnerThread() == activeDropdownThread;
    }

    public Rect getDropdownMenuRect() {
        return dropdownMenuRect;
    }

    public int getActiveDropdownHighlight() {
        return activeDropdownHighlight;
    }

    public int getActiveDropdownScroll() {
        return activeDropdownScroll;
    }

    private void openDropdown(ParamSlot slot) {
        cancelInlineAndVarCreation();
        activeDropdownExpr = slot.getParentExpr();
        activeDropdownBlock = slot.getParentExpr() == null ? slot.getOwnerBlock() : null;
        activeDropdownThread = (slot.getParentExpr() == null && slot.getOwnerBlock() == null) ? slot.getOwnerThread() : null;
        activeDropdownSlotIndex = slot.getSlotIndexInOwner();
        activeDropdownOptions = slot.getDropdownOptions();
        activeDropdownDraggingThumb = false;
        String curKey = slot.getTextValue();
        int selIdx = 0;
        for (int i = 0; i < activeDropdownOptions.size(); i++) {
            if (activeDropdownOptions.get(i).key.equals(curKey)) {
                selIdx = i;
                break;
            }
        }
        activeDropdownHighlight = selIdx;
        int maxScroll = Math.max(0, activeDropdownOptions.size() - DROPDOWN_MAX_VISIBLE_ROWS);
        activeDropdownScroll = Math.max(0, Math.min(maxScroll, selIdx - DROPDOWN_MAX_VISIBLE_ROWS / 2));
        if (lastRenderContext != null) {
            updateDropdownGeometry(lastRenderContext, slot);
        }
    }

    public void closeDropdown() {
        activeDropdownThread = null;
        activeDropdownBlock = null;
        activeDropdownExpr = null;
        activeDropdownSlotIndex = -1;
        activeDropdownOptions = Collections.emptyList();
        activeDropdownScroll = 0;
        activeDropdownHighlight = -1;
        activeDropdownDraggingThumb = false;
        dropdownTriggerScreenRect = new Rect(0, 0, 0, 0);
        dropdownMenuRect = new Rect(0, 0, 0, 0);
        dropdownScrollbarTrackRect = new Rect(0, 0, 0, 0);
        dropdownScrollbarThumbRect = new Rect(0, 0, 0, 0);
        dropdownFlippedUp = false;
    }

    private ParamSlot findActiveDropdownSlot() {
        if (!isDropdownOpen() || lastLayout == null) {
            return null;
        }
        for (ParamSlot s : lastLayout.allParamSlots) {
            if (s.getKind() == ParamSlot.ParamKind.DROPDOWN && matchesActiveDropdown(s)) {
                return s;
            }
        }
        return null;
    }

    private void updateDropdownGeometry(IRenderContext rc, ParamSlot slot) {
        dropdownTriggerScreenRect = worldToScreenRect(slot.getBounds());
        float scale = viewport.getZoom();
        activeDropdownScale = scale;
        int total = activeDropdownOptions.size();
        int visible = Math.min(DROPDOWN_MAX_VISIBLE_ROWS, total);
        boolean hasScroll = total > DROPDOWN_MAX_VISIBLE_ROWS;
        int maxOptW = 0;
        for (InfoCatalog.Option opt : activeDropdownOptions) {
            int rowW = 3 + (opt.badge != InfoCatalog.BadgeKind.ENUM ? 13 : 0) + rc.measureTextWidth(opt.label) + 8;
            maxOptW = Math.max(maxOptW, rowW);
        }
        dropdownLogicalW = Math.max(slot.getBounds().w, maxOptW + (hasScroll ? DROPDOWN_SCROLLBAR_WIDTH : 0));
        dropdownLogicalH = visible * DROPDOWN_ROW_HEIGHT;
        int menuW = Math.max(1, (int) Math.round(dropdownLogicalW * scale));
        int menuH = Math.max(1, (int) Math.round(dropdownLogicalH * scale));
        int mx = dropdownTriggerScreenRect.x;
        if (mx + menuW > screenWidth - 6) {
            mx = Math.max(6, screenWidth - menuW - 6);
        }
        int my = dropdownTriggerScreenRect.bottom();
        dropdownFlippedUp = false;
        if (my + menuH > screenHeight - 6) {
            my = Math.max(6, dropdownTriggerScreenRect.y - menuH);
            dropdownFlippedUp = true;
        }
        dropdownMenuRect = new Rect(mx, my, menuW, menuH);

        if (hasScroll) {
            int logicalTrackX = dropdownLogicalW - DROPDOWN_SCROLLBAR_WIDTH;
            int logicalTrackH = Math.max(1, dropdownLogicalH - 2);
            int logicalThumbH = Math.max(12, logicalTrackH * visible / total);
            int maxScroll = Math.max(1, total - visible);
            int logicalThumbY = 1 + (logicalTrackH - logicalThumbH) * activeDropdownScroll / maxScroll;
            dropdownScrollbarTrackRect = new Rect(
                    mx + (int) Math.round(logicalTrackX * scale),
                    my + (int) Math.round(scale),
                    Math.max(2, (int) Math.round((DROPDOWN_SCROLLBAR_WIDTH - 1) * scale)),
                    Math.max(1, (int) Math.round(logicalTrackH * scale))
            );
            dropdownScrollbarThumbRect = new Rect(
                    mx + (int) Math.round(logicalTrackX * scale),
                    my + (int) Math.round(logicalThumbY * scale),
                    Math.max(2, (int) Math.round((DROPDOWN_SCROLLBAR_WIDTH - 1) * scale)),
                    Math.max(4, (int) Math.round(logicalThumbH * scale))
            );
        } else {
            dropdownScrollbarTrackRect = new Rect(0, 0, 0, 0);
            dropdownScrollbarThumbRect = new Rect(0, 0, 0, 0);
        }
    }

    private void renderActiveDropdownMenu(IRenderContext rc, ParamSlot slot, int mouseX, int mouseY) {
        updateDropdownGeometry(rc, slot);
        int total = activeDropdownOptions.size();
        int visible = Math.min(DROPDOWN_MAX_VISIBLE_ROWS, total);
        boolean hasScroll = total > DROPDOWN_MAX_VISIBLE_ROWS;
        String currentKey = slot.getTextValue();
        Rect mr = dropdownMenuRect;
        float scale = Math.max(0.05f, activeDropdownScale);
        double localMouseX = (mouseX - mr.x) / scale;
        double localMouseY = (mouseY - mr.y) / scale;
        int logicalTrackX = dropdownLogicalW - DROPDOWN_SCROLLBAR_WIDTH;

        rc.nextLayer();
        rc.pushMatrix();
        rc.translate(mr.x, mr.y);
        rc.scale(activeDropdownScale, activeDropdownScale);

        rc.fillRect(1, 1, Math.max(0, dropdownLogicalW - 2), Math.max(0, dropdownLogicalH - 2), 0xFF1E2228);

        int hoverOptIdx = -1;
        int contentW = hasScroll ? logicalTrackX : dropdownLogicalW;
        for (int row = 0; row < visible; row++) {
            int idx = activeDropdownScroll + row;
            if (idx < 0 || idx >= total) {
                break;
            }
            InfoCatalog.Option opt = activeDropdownOptions.get(idx);
            int ry = row * DROPDOWN_ROW_HEIGHT;
            boolean hovering = localMouseX >= 0 && localMouseX < contentW
                    && localMouseY >= ry && localMouseY < ry + DROPDOWN_ROW_HEIGHT;
            if (hovering) {
                hoverOptIdx = idx;
                activeDropdownHighlight = idx;
            }
            boolean selected = opt.key.equals(currentKey);
            int rowBg = 0;
            int rowFg = 0xFFE2E8F0;
            if (idx == activeDropdownHighlight && hovering) {
                rowBg = 0xFF2B4C6F;
                rowFg = 0xFFFFFFFF;
            } else if (selected) {
                rowBg = 0xFF5A5F66;
                rowFg = 0xFFFFFFFF;
            } else if (idx == activeDropdownHighlight) {
                rowBg = 0xFF2B4C6F;
                rowFg = 0xFFFFFFFF;
            }
            if (rowBg != 0) {
                rc.fillRect(1, ry + (row == 0 ? 1 : 0), Math.max(0, contentW - 1),
                        DROPDOWN_ROW_HEIGHT - (row == 0 ? 1 : 0) - (row == visible - 1 ? 1 : 0), rowBg);
            }
            int cx = 3;
            if (opt.badge != InfoCatalog.BadgeKind.ENUM) {
                UiIcons.drawTypeBadge(rc, cx, ry + (DROPDOWN_ROW_HEIGHT - 9) / 2, opt.badge, false);
                cx += 13;
            }
            rc.drawText(opt.label, cx, BlockShapeRenderer.centerTextY(ry, DROPDOWN_ROW_HEIGHT, rc), rowFg, false);
        }

        if (hasScroll) {
            int logicalTrackH = Math.max(1, dropdownLogicalH - 2);
            int logicalThumbH = Math.max(12, logicalTrackH * visible / total);
            int maxScroll = Math.max(1, total - visible);
            int logicalThumbY = 1 + (logicalTrackH - logicalThumbH) * activeDropdownScroll / maxScroll;
            rc.fillRect(logicalTrackX, 1, DROPDOWN_SCROLLBAR_WIDTH - 1, logicalTrackH, 0xFF343942);
            boolean thumbActive = activeDropdownDraggingThumb || dropdownScrollbarThumbRect.contains(mouseX, mouseY);
            rc.fillRect(logicalTrackX, logicalThumbY, DROPDOWN_SCROLLBAR_WIDTH - 1, logicalThumbH,
                    thumbActive ? 0xFF8B949E : 0xFF68707C);
        }

        rc.nextLayer();
        rc.drawBorder(0, 0, dropdownLogicalW, dropdownLogicalH, 0xFF3B424D, 1);
        rc.popMatrix();

        // Side tooltip card for highlighted option when description is present
        int tipIdx = hoverOptIdx >= 0 ? hoverOptIdx : activeDropdownHighlight;
        if (tipIdx >= 0 && tipIdx < total) {
            InfoCatalog.Option tipOpt = activeDropdownOptions.get(tipIdx);
            if (tipOpt.zhDescription != null && !tipOpt.zhDescription.isEmpty()) {
                renderDropdownSideTooltip(rc, mr, tipOpt);
            }
        }
    }

    private void renderDropdownSideTooltip(IRenderContext rc, Rect menuRect, InfoCatalog.Option opt) {
        int maxTextW = 170;
        int fontH = Math.max(9, rc.getFontHeight());
        List<String> lines = wrapText(rc, opt.zhDescription, maxTextW);
        int contentW = rc.measureTextWidth(opt.label);
        for (String line : lines) {
            contentW = Math.max(contentW, rc.measureTextWidth(line));
        }
        int cardW = contentW + 16;
        int cardH = 12 + fontH + (lines.isEmpty() ? 0 : (4 + lines.size() * (fontH + 2)));
        int tx = menuRect.right() + 6;
        if (tx + cardW > screenWidth - 6) {
            tx = Math.max(6, menuRect.x - cardW - 6);
        }
        int ty = Math.max(6, Math.min(screenHeight - cardH - 6, menuRect.y));
        rc.nextLayer();
        rc.fillRect(tx + 1, ty + 1, Math.max(0, cardW - 2), Math.max(0, cardH - 2), 0xF210141A);
        rc.nextLayer();
        rc.drawBorder(tx, ty, cardW, cardH, 0xFF00A8E8, 1);
        rc.drawText(opt.label, tx + 8, ty + 6, 0xFF38BDF8, true);
        int ly = ty + 6 + fontH + 4;
        for (String line : lines) {
            rc.drawText(line, tx + 8, ly, 0xFFE2E8F0, false);
            ly += fontH + 2;
        }
    }

    private boolean handleDropdownMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            closeDropdown();
            return true;
        }
        boolean hasScroll = activeDropdownOptions.size() > DROPDOWN_MAX_VISIBLE_ROWS;
        if (hasScroll && dropdownScrollbarTrackRect.contains(mouseX, mouseY)) {
            if (dropdownScrollbarThumbRect.contains(mouseX, mouseY)) {
                activeDropdownDraggingThumb = true;
                activeDropdownThumbDragOffsetY = (int) Math.round(mouseY) - dropdownScrollbarThumbRect.y;
            } else {
                int maxScroll = Math.max(0, activeDropdownOptions.size() - DROPDOWN_MAX_VISIBLE_ROWS);
                double rel = (mouseY - dropdownScrollbarTrackRect.y) / Math.max(1.0, dropdownScrollbarTrackRect.h);
                activeDropdownScroll = Math.max(0, Math.min(maxScroll, (int) Math.round(rel * maxScroll)));
            }
            return true;
        }
        if (dropdownMenuRect.contains(mouseX, mouseY)) {
            double localY = (mouseY - dropdownMenuRect.y) / Math.max(0.05f, activeDropdownScale);
            int row = (int) (localY / DROPDOWN_ROW_HEIGHT);
            int idx = activeDropdownScroll + row;
            if (idx >= 0 && idx < activeDropdownOptions.size()) {
                commitDropdownSelection(activeDropdownOptions.get(idx).key);
            }
            return true;
        }
        closeDropdown();
        return true;
    }

    private void updateDropdownScrollFromThumbDrag(double mouseY) {
        int total = activeDropdownOptions.size();
        int visible = Math.min(DROPDOWN_MAX_VISIBLE_ROWS, total);
        int maxScroll = Math.max(0, total - visible);
        if (maxScroll <= 0) {
            activeDropdownScroll = 0;
            return;
        }
        int trackH = dropdownScrollbarTrackRect.h;
        int thumbH = dropdownScrollbarThumbRect.h;
        int travel = Math.max(1, trackH - thumbH);
        int targetY = (int) Math.round(mouseY) - activeDropdownThumbDragOffsetY;
        double ratio = Math.max(0.0, Math.min(1.0, (targetY - dropdownScrollbarTrackRect.y) / (double) travel));
        activeDropdownScroll = Math.max(0, Math.min(maxScroll, (int) Math.round(ratio * maxScroll)));
    }

    private boolean handleDropdownKeyPressed(int keyCode) {
        int total = activeDropdownOptions.size();
        if (keyCode == UiKeyCodes.KEY_ESCAPE) {
            closeDropdown();
            playSound(UiSoundEvent.BUTTON_CLICK);
            return true;
        }
        if (keyCode == UiKeyCodes.KEY_UP) {
            if (total > 0) {
                activeDropdownHighlight = activeDropdownHighlight <= 0 ? (total - 1) : (activeDropdownHighlight - 1);
                ensureDropdownHighlightVisible();
            }
            return true;
        }
        if (keyCode == UiKeyCodes.KEY_DOWN) {
            if (total > 0) {
                activeDropdownHighlight = (activeDropdownHighlight + 1) % total;
                ensureDropdownHighlightVisible();
            }
            return true;
        }
        if (keyCode == UiKeyCodes.KEY_ENTER || keyCode == UiKeyCodes.KEY_KP_ENTER) {
            if (activeDropdownHighlight >= 0 && activeDropdownHighlight < total) {
                commitDropdownSelection(activeDropdownOptions.get(activeDropdownHighlight).key);
            } else {
                closeDropdown();
            }
            return true;
        }
        return true;
    }

    private void ensureDropdownHighlightVisible() {
        int maxScroll = Math.max(0, activeDropdownOptions.size() - DROPDOWN_MAX_VISIBLE_ROWS);
        if (activeDropdownHighlight < activeDropdownScroll) {
            activeDropdownScroll = Math.max(0, activeDropdownHighlight);
        } else if (activeDropdownHighlight >= activeDropdownScroll + DROPDOWN_MAX_VISIBLE_ROWS) {
            activeDropdownScroll = Math.min(maxScroll, activeDropdownHighlight - DROPDOWN_MAX_VISIBLE_ROWS + 1);
        }
    }

    private void commitDropdownSelection(String selectedKey) {
        ParamSlot slot = findActiveDropdownSlot();
        if (slot != null && selectedKey != null) {
            String prev = slot.getTextValue();
            if (!selectedKey.equals(prev)) {
                undoRedo.pushSnapshot(document);
                slot.setTextValue(selectedKey);
                revalidateDocument();
            }
            playSound(UiSoundEvent.BUTTON_CLICK);
        }
        closeDropdown();
    }

    // --- Custom instruction creation wizard (函数封装.mp4) ---

    public boolean isCustomWizardOpen() {
        return customWizardMode != CustomWizardMode.NONE;
    }

    public CustomWizardMode getCustomWizardMode() {
        return customWizardMode;
    }

    public String getCustomWizardError() {
        return customWizardError;
    }

    public Rect getCreateCustomButtonRect() {
        return createCustomButtonRect;
    }

    public Rect getWizBtnCancelRect() {
        return wizBtnCancelRect;
    }

    public Rect getWizBtnConfirmRect() {
        return wizBtnConfirmRect;
    }

    public Rect getWizBtnAddTextRect() {
        return wizBtnAddTextRect;
    }

    public Rect getWizBtnAddParamRect() {
        return wizBtnAddParamRect;
    }

    public void openCustomWizard() {
        closeDropdown();
        cancelInlineAndVarCreation();
        closeQuickFix();
        customWizardMode = CustomWizardMode.ENTER_NAME;
        customWizardName = "";
        customWizardParts.clear();
        customWizardInput = "";
        customWizardError = "";
    }

    public void closeCustomWizard() {
        customWizardMode = CustomWizardMode.NONE;
        customWizardName = "";
        customWizardParts.clear();
        customWizardInput = "";
        customWizardError = "";
    }

    private void rebuildCustomWizardLayout() {
        wizDialogRect = new Rect(0, 0, 0, 0);
        wizBtnCancelRect = new Rect(0, 0, 0, 0);
        wizBtnConfirmRect = new Rect(0, 0, 0, 0);
        wizBtnAddTextRect = new Rect(0, 0, 0, 0);
        wizBtnAddParamRect = new Rect(0, 0, 0, 0);
        wizBtnUndoPartRect = new Rect(0, 0, 0, 0);
        wizInputBoxRect = new Rect(0, 0, 0, 0);
        wizPreviewRect = new Rect(0, 0, 0, 0);
        if (!isCustomWizardOpen()) {
            return;
        }
        if (customWizardMode == CustomWizardMode.BUILDER) {
            int dw = 340;
            int dh = 158;
            int dx = Math.max(8, (screenWidth - dw) / 2);
            int dy = Math.max(16, (screenHeight - dh) / 2);
            wizDialogRect = new Rect(dx, dy, dw, dh);
            wizPreviewRect = new Rect(dx + 14, dy + 60, dw - 28, 52);
            int by = dy + dh - 30;
            wizBtnCancelRect = new Rect(dx + 14, by, 64, 20);
            wizBtnAddTextRect = new Rect(dx + 88, by, 72, 20);
            wizBtnAddParamRect = new Rect(dx + 170, by, 72, 20);
            wizBtnConfirmRect = new Rect(dx + 252, by, 74, 20);
            if (customWizardParts.size() > 1) {
                wizBtnUndoPartRect = new Rect(wizPreviewRect.right() - 48, wizPreviewRect.y + 4, 44, 15);
            }
        } else {
            int dw = 264;
            int dh = 96;
            int dx = Math.max(8, (screenWidth - dw) / 2);
            int dy = Math.max(16, (screenHeight - dh) / 2);
            wizDialogRect = new Rect(dx, dy, dw, dh);
            wizInputBoxRect = new Rect(dx + 16, dy + 30, dw - 32, 20);
            int by = dy + dh - 28;
            wizBtnCancelRect = new Rect(dx + 38, by, 80, 20);
            wizBtnConfirmRect = new Rect(dx + 146, by, 80, 20);
        }
    }

    private void renderCustomWizardDialog(IRenderContext rc, int mouseX, int mouseY) {
        rebuildCustomWizardLayout();
        Rect r = wizDialogRect;
        rc.nextLayer();
        rc.fillRect(0, 0, screenWidth, screenHeight, 0x88000000);
        rc.fillRect(r.x + 1, r.y + 1, Math.max(0, r.w - 2), Math.max(0, r.h - 2), 0xF5171A21);
        rc.nextLayer();
        rc.drawBorder(r.x, r.y, r.w, r.h, 0xFF38BDF8, 1);

        if (customWizardMode == CustomWizardMode.BUILDER) {
            rc.drawText("创建自定义指令", r.x + 14, r.y + 12, 0xFFFFFFFF, true);
            rc.drawText("自定义指令可封装一串可复用操作；创建后会在画布生成紫色定义块", r.x + 14, r.y + 29, 0xFF94A3B8, false);
            rc.drawText("并在左侧「自定义」面板生成对应的可调用指令块。", r.x + 14, r.y + 42, 0xFF94A3B8, false);

            // Live purple definition hat preview box
            rc.fillRect(wizPreviewRect.x, wizPreviewRect.y, wizPreviewRect.w, wizPreviewRect.h, 0xFF10141A);
            rc.drawBorder(wizPreviewRect.x, wizPreviewRect.y, wizPreviewRect.w, wizPreviewRect.h, 0xFF2B313C, 1);
            EditorCustomDef previewDef = new EditorCustomDef(0, 0, customWizardName, customWizardParts);
            BlockLayoutEngine.CustomDefLayout pl = layoutEngine.layoutCustomDefPreview(previewDef, rc);
            int natW = pl.hatHeaderBounds.w;
            int natH = pl.hatCapBounds.h + pl.hatHeaderBounds.h;
            float maxW = Math.max(40, wizPreviewRect.w - 16);
            float scale = natW > maxW ? Math.max(0.55f, maxW / natW) : 1.0f;
            int px = wizPreviewRect.x + Math.max(6, (wizPreviewRect.w - Math.round(natW * scale)) / 2);
            int py = wizPreviewRect.y + Math.max(6, (wizPreviewRect.h - Math.round(natH * scale)) / 2);
            rc.pushMatrix();
            rc.translate(px, py);
            rc.scale(scale, scale);
            renderCustomDefHeaderOnly(rc, pl, false);
            rc.popMatrix();

            if (wizBtnUndoPartRect.w > 0) {
                boolean uh = wizBtnUndoPartRect.contains(mouseX, mouseY);
                BlockShapeRenderer.drawTactileButton(rc, wizBtnUndoPartRect.x, wizBtnUndoPartRect.y,
                        wizBtnUndoPartRect.w, wizBtnUndoPartRect.h, "撤销段",
                        uh ? 0xFF475569 : 0xFF252A33, 0xFFE2E8F0, false, uh);
            }

            boolean ch = wizBtnCancelRect.contains(mouseX, mouseY);
            boolean th = wizBtnAddTextRect.contains(mouseX, mouseY);
            boolean ph = wizBtnAddParamRect.contains(mouseX, mouseY);
            boolean okh = wizBtnConfirmRect.contains(mouseX, mouseY);
            BlockShapeRenderer.drawTactileButton(rc, wizBtnCancelRect.x, wizBtnCancelRect.y,
                    wizBtnCancelRect.w, wizBtnCancelRect.h, "取消",
                    ch ? 0xFF334155 : 0xFF252A33, 0xFFE2E8F0, false, ch);
            BlockShapeRenderer.drawTactileButton(rc, wizBtnAddTextRect.x, wizBtnAddTextRect.y,
                    wizBtnAddTextRect.w, wizBtnAddTextRect.h, "添加文本",
                    th ? 0xFF475569 : 0xFF2D3644, 0xFFFFFFFF, false, th);
            BlockShapeRenderer.drawTactileButton(rc, wizBtnAddParamRect.x, wizBtnAddParamRect.y,
                    wizBtnAddParamRect.w, wizBtnAddParamRect.h, "添加参数",
                    ph ? 0xFFF59E0B : 0xFFD97706, 0xFFFFFFFF, false, ph);
            BlockShapeRenderer.drawTactileButton(rc, wizBtnConfirmRect.x, wizBtnConfirmRect.y,
                    wizBtnConfirmRect.w, wizBtnConfirmRect.h, "创建",
                    okh ? 0xFF38BDF8 : 0xFF00A8E8, 0xFFFFFFFF, false, okh);
        } else {
            String title = customWizardMode == CustomWizardMode.ENTER_NAME
                    ? "请输入自定义指令名称"
                    : (customWizardMode == CustomWizardMode.ADD_TEXT ? "添加文本段" : "添加参数名");
            rc.drawText(title, r.x + 16, r.y + 12, 0xFFFFFFFF, true);

            Rect ib = wizInputBoxRect;
            rc.fillRect(ib.x, ib.y, ib.w, ib.h, 0xFF0E1116);
            rc.drawBorder(ib.x, ib.y, ib.w, ib.h, customWizardError.isEmpty() ? 0xFF38BDF8 : 0xFFF87171, 1);
            String disp = customWizardInput + ((System.currentTimeMillis() / 500L) % 2 == 0 ? "|" : "");
            rc.drawText(disp, ib.x + 6, BlockShapeRenderer.centerTextY(ib.y, ib.h, rc), 0xFFFFFFFF, false);

            if (!customWizardError.isEmpty()) {
                rc.drawText(customWizardError, r.x + 16, ib.bottom() + 4, 0xFFF87171, false);
            }

            boolean ch = wizBtnCancelRect.contains(mouseX, mouseY);
            boolean okh = wizBtnConfirmRect.contains(mouseX, mouseY);
            BlockShapeRenderer.drawTactileButton(rc, wizBtnCancelRect.x, wizBtnCancelRect.y,
                    wizBtnCancelRect.w, wizBtnCancelRect.h, "取消",
                    ch ? 0xFF334155 : 0xFF252A33, 0xFFE2E8F0, false, ch);
            BlockShapeRenderer.drawTactileButton(rc, wizBtnConfirmRect.x, wizBtnConfirmRect.y,
                    wizBtnConfirmRect.w, wizBtnConfirmRect.h, "确定",
                    okh ? 0xFF38BDF8 : 0xFF00A8E8, 0xFFFFFFFF, false, okh);
        }
    }

    private boolean handleCustomWizardMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return true;
        }
        rebuildCustomWizardLayout();
        if (customWizardMode == CustomWizardMode.BUILDER) {
            if (wizBtnCancelRect.contains(mouseX, mouseY)) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                closeCustomWizard();
            } else if (wizBtnAddTextRect.contains(mouseX, mouseY)) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                customWizardMode = CustomWizardMode.ADD_TEXT;
                customWizardInput = "";
                customWizardError = "";
            } else if (wizBtnAddParamRect.contains(mouseX, mouseY)) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                customWizardMode = CustomWizardMode.ADD_PARAM;
                customWizardInput = "";
                customWizardError = "";
            } else if (wizBtnUndoPartRect.w > 0 && wizBtnUndoPartRect.contains(mouseX, mouseY)) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                if (customWizardParts.size() > 1) {
                    customWizardParts.remove(customWizardParts.size() - 1);
                }
            } else if (wizBtnConfirmRect.contains(mouseX, mouseY)) {
                commitCustomWizardCreate();
            }
        } else {
            if (wizBtnCancelRect.contains(mouseX, mouseY)) {
                playSound(UiSoundEvent.BUTTON_CLICK);
                if (customWizardMode == CustomWizardMode.ENTER_NAME) {
                    closeCustomWizard();
                } else {
                    customWizardMode = CustomWizardMode.BUILDER;
                    customWizardError = "";
                }
            } else if (wizBtnConfirmRect.contains(mouseX, mouseY)) {
                commitCustomWizardInput();
            }
        }
        return true;
    }

    private boolean handleCustomWizardKeyPressed(int keyCode) {
        if (keyCode == UiKeyCodes.KEY_ESCAPE) {
            playSound(UiSoundEvent.BUTTON_CLICK);
            if (customWizardMode == CustomWizardMode.ADD_TEXT || customWizardMode == CustomWizardMode.ADD_PARAM) {
                customWizardMode = CustomWizardMode.BUILDER;
                customWizardError = "";
            } else {
                closeCustomWizard();
            }
            return true;
        }
        if (customWizardMode == CustomWizardMode.BUILDER) {
            if (keyCode == UiKeyCodes.KEY_ENTER) {
                commitCustomWizardCreate();
            }
            return true;
        }
        if (keyCode == UiKeyCodes.KEY_BACKSPACE) {
            if (!customWizardInput.isEmpty()) {
                customWizardInput = customWizardInput.substring(0, customWizardInput.length() - 1);
                customWizardError = "";
            }
            return true;
        }
        if (keyCode == UiKeyCodes.KEY_ENTER) {
            commitCustomWizardInput();
            return true;
        }
        return true;
    }

    private boolean handleCustomWizardCharTyped(char ch) {
        if (customWizardMode == CustomWizardMode.BUILDER) {
            return true;
        }
        if (ch >= 32 && ch != 127) {
            customWizardInput = customWizardInput + ch;
            customWizardError = "";
        }
        return true;
    }

    private void commitCustomWizardInput() {
        String trimmed = customWizardInput.trim();
        if (customWizardMode == CustomWizardMode.ENTER_NAME) {
            if (trimmed.isEmpty()) {
                customWizardError = "名称不能为空";
                playSound(UiSoundEvent.ERROR_BEEP);
                return;
            }
            if (document != null && document.findCustomBlockDef(trimmed) != null) {
                customWizardError = "该自定义指令名称已存在";
                playSound(UiSoundEvent.ERROR_BEEP);
                return;
            }
            customWizardName = trimmed;
            customWizardParts.clear();
            customWizardParts.add(CustomBlockPart.text(trimmed));
            customWizardMode = CustomWizardMode.BUILDER;
            customWizardInput = "";
            customWizardError = "";
            playSound(UiSoundEvent.BUTTON_CLICK);
        } else if (customWizardMode == CustomWizardMode.ADD_TEXT) {
            if (trimmed.isEmpty()) {
                customWizardError = "文本不能为空";
                playSound(UiSoundEvent.ERROR_BEEP);
                return;
            }
            customWizardParts.add(CustomBlockPart.text(trimmed));
            customWizardMode = CustomWizardMode.BUILDER;
            customWizardInput = "";
            customWizardError = "";
            playSound(UiSoundEvent.BUTTON_CLICK);
        } else if (customWizardMode == CustomWizardMode.ADD_PARAM) {
            String paramName = trimmed.replace(' ', '_');
            if (paramName.isEmpty()) {
                customWizardError = "参数名不能为空";
                playSound(UiSoundEvent.ERROR_BEEP);
                return;
            }
            for (CustomBlockPart part : customWizardParts) {
                if (part.getKind() == CustomBlockPart.Kind.PARAM && paramName.equals(part.getText())) {
                    customWizardError = "参数名 '" + paramName + "' 已被使用";
                    playSound(UiSoundEvent.ERROR_BEEP);
                    return;
                }
            }
            customWizardParts.add(CustomBlockPart.param(paramName));
            customWizardMode = CustomWizardMode.BUILDER;
            customWizardInput = "";
            customWizardError = "";
            playSound(UiSoundEvent.BUTTON_CLICK);
        }
    }

    private void commitCustomWizardCreate() {
        if (document == null || customWizardName.isEmpty()) {
            closeCustomWizard();
            return;
        }
        undoRedo.pushSnapshot(document);
        int canvasW = Math.max(200, screenWidth - getCanvasLeft());
        double wx = viewport.screenToWorldX(getCanvasLeft() + canvasW * 0.45, getCanvasLeft());
        double wy = viewport.screenToWorldY(screenHeight * 0.45, 0);
        EditorCustomDef newDef = new EditorCustomDef(wx, wy, customWizardName, customWizardParts);
        document.getCustomDefs().add(newDef);
        clearSelection();
        selectedCustomDef = newDef;
        refreshCustomPalette();
        revalidateDocument();
        playSound(UiSoundEvent.CREATE_ITEM);
        setStatus("已创建自定义指令: " + customWizardName, 0xFF4ADE80);
        closeCustomWizard();
    }

    // --- Custom instruction cascade deletion & confirmation modal ---

    public boolean isCustomDeleteConfirmOpen() {
        return pendingDeleteCustomDef != null;
    }

    public int getPendingDeleteCustomDefUsages() {
        return pendingDeleteCustomDefUsages;
    }

    public Rect getCustomDeleteConfirmRect() {
        return customDeleteConfirmRect;
    }

    public Rect getCustomDeleteCancelRect() {
        return customDeleteCancelRect;
    }

    private void clearCustomDeleteConfirm() {
        pendingDeleteCustomDef = null;
        pendingDeleteCustomDefUsages = 0;
        pendingDeleteCustomDefSnapshotPushed = false;
    }

    private int countCustomCallUsages(String customName) {
        if (document == null || customName == null || customName.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (EditorThread t : document.getThreads()) {
            total += countCustomCallUsagesInList(t.getBody(), customName);
        }
        for (EditorCustomDef def : document.getCustomDefs()) {
            total += countCustomCallUsagesInList(def.getBody(), customName);
        }
        for (FloatingStack fs : document.getFloatingStacks()) {
            total += countCustomCallUsagesInList(fs.getBlocks(), customName);
        }
        return total;
    }

    private static int countCustomCallUsagesInList(List<EditorBlock> list, String customName) {
        if (list == null || list.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (EditorBlock b : list) {
            if (b.getOp() == BlockOp.CALL_CUSTOM && customName.equals(b.getCustomBlockName())) {
                count++;
            }
            if (b.isCBlock()) {
                count += countCustomCallUsagesInList(b.getDoBlocks(), customName);
                count += countCustomCallUsagesInList(b.getElseBlocks(), customName);
            }
        }
        return count;
    }

    private int removeCustomCallUsages(String customName) {
        if (document == null || customName == null || customName.isEmpty()) {
            return 0;
        }
        int removed = 0;
        for (EditorThread t : document.getThreads()) {
            removed += removeCustomCallUsagesInList(t.getBody(), customName);
        }
        for (EditorCustomDef def : document.getCustomDefs()) {
            removed += removeCustomCallUsagesInList(def.getBody(), customName);
        }
        for (FloatingStack fs : document.getFloatingStacks()) {
            removed += removeCustomCallUsagesInList(fs.getBlocks(), customName);
        }
        pruneEmptyFloatingStacks();
        return removed;
    }

    private static int removeCustomCallUsagesInList(List<EditorBlock> list, String customName) {
        if (list == null || list.isEmpty()) {
            return 0;
        }
        int removed = 0;
        for (int i = list.size() - 1; i >= 0; i--) {
            EditorBlock b = list.get(i);
            if (b.isCBlock()) {
                removed += removeCustomCallUsagesInList(b.getDoBlocks(), customName);
                removed += removeCustomCallUsagesInList(b.getElseBlocks(), customName);
            }
            if (b.getOp() == BlockOp.CALL_CUSTOM && customName.equals(b.getCustomBlockName())) {
                list.remove(i);
                removed++;
            }
        }
        return removed;
    }

    private void requestDeleteCustomDef(EditorCustomDef def, boolean snapshotAlreadyPushed, boolean restorePosOnCancel) {
        if (def == null || document == null) {
            return;
        }
        int usages = countCustomCallUsages(def.getName());
        if (usages <= 0) {
            executeDeleteCustomDef(def, 0, snapshotAlreadyPushed);
            return;
        }
        if (restorePosOnCancel) {
            def.setX(customDefOriginX);
            def.setY(customDefOriginY);
        }
        closeDropdown();
        cancelInlineAndVarCreation();
        closeQuickFix();
        pendingDeleteCustomDef = def;
        pendingDeleteCustomDefUsages = usages;
        pendingDeleteCustomDefSnapshotPushed = snapshotAlreadyPushed;
        playSound(UiSoundEvent.BUTTON_CLICK);
    }

    private void executeDeleteCustomDef(EditorCustomDef def, int knownUsages, boolean snapshotAlreadyPushed) {
        if (def == null || document == null) {
            return;
        }
        if (!snapshotAlreadyPushed) {
            undoRedo.pushSnapshot(document);
        }
        String name = def.getName();
        document.getCustomDefs().remove(def);
        document.getCustomBlocks().removeIf(cb -> name.equals(cb.getName()));
        int removedCalls = removeCustomCallUsages(name);
        clearCustomDeleteConfirm();
        clearSelection();
        refreshCustomPalette();
        revalidateDocument();
        playSound(UiSoundEvent.DELETE_BLOCK);
        if (removedCalls > 0) {
            setStatus("已删除自定义指令及 " + removedCalls + " 处调用", 0xFFFACC15);
        } else {
            setStatus("已删除自定义指令: " + name, 0xFFFACC15);
        }
    }

    private void rebuildCustomDeleteDialogLayout() {
        customDeleteDialogRect = new Rect(0, 0, 0, 0);
        customDeleteConfirmRect = new Rect(0, 0, 0, 0);
        customDeleteCancelRect = new Rect(0, 0, 0, 0);
        if (!isCustomDeleteConfirmOpen()) {
            return;
        }
        int dw = 276;
        int dh = 98;
        int dx = Math.max(8, (screenWidth - dw) / 2);
        int dy = Math.max(16, (screenHeight - dh) / 2);
        customDeleteDialogRect = new Rect(dx, dy, dw, dh);
        int by = dy + dh - 28;
        customDeleteCancelRect = new Rect(dx + 46, by, 84, 20);
        customDeleteConfirmRect = new Rect(dx + 146, by, 84, 20);
    }

    private void renderCustomDeleteConfirmDialog(IRenderContext rc, int mouseX, int mouseY) {
        rebuildCustomDeleteDialogLayout();
        Rect r = customDeleteDialogRect;
        rc.nextLayer();
        rc.fillRect(0, 0, screenWidth, screenHeight, 0x88000000);
        rc.fillRect(r.x + 1, r.y + 1, Math.max(0, r.w - 2), Math.max(0, r.h - 2), 0xF5171A21);
        rc.nextLayer();
        rc.drawBorder(r.x, r.y, r.w, r.h, 0xFF38BDF8, 1);

        String name = pendingDeleteCustomDef != null ? pendingDeleteCustomDef.getName() : "";
        rc.drawText("确认删除自定义指令？", r.x + 14, r.y + 12, 0xFFFFFFFF, true);
        rc.drawText("「" + name + "」在画布中已有 " + pendingDeleteCustomDefUsages + " 处调用", r.x + 14, r.y + 32, 0xFFE2E8F0, false);
        rc.drawText("确认后将同时删除定义与全部调用指令。", r.x + 14, r.y + 46, 0xFF94A3B8, false);

        boolean ch = customDeleteCancelRect.contains(mouseX, mouseY);
        boolean okh = customDeleteConfirmRect.contains(mouseX, mouseY);
        BlockShapeRenderer.drawTactileButton(rc, customDeleteCancelRect.x, customDeleteCancelRect.y,
                customDeleteCancelRect.w, customDeleteCancelRect.h, "取消",
                ch ? 0xFF334155 : 0xFF252A33, 0xFFE2E8F0, false, ch);
        BlockShapeRenderer.drawTactileButton(rc, customDeleteConfirmRect.x, customDeleteConfirmRect.y,
                customDeleteConfirmRect.w, customDeleteConfirmRect.h, "确认删除",
                okh ? 0xFFDC2626 : 0xFF991B1B, 0xFFFFFFFF, false, okh);
    }

    private boolean handleCustomDeleteConfirmMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return true;
        }
        rebuildCustomDeleteDialogLayout();
        if (customDeleteConfirmRect.contains(mouseX, mouseY)) {
            executeDeleteCustomDef(pendingDeleteCustomDef, pendingDeleteCustomDefUsages, pendingDeleteCustomDefSnapshotPushed);
        } else if (customDeleteCancelRect.contains(mouseX, mouseY)) {
            clearCustomDeleteConfirm();
            playSound(UiSoundEvent.BUTTON_CLICK);
        }
        return true;
    }

    private boolean handleCustomDeleteConfirmKeyPressed(int keyCode) {
        if (keyCode == UiKeyCodes.KEY_ESCAPE) {
            clearCustomDeleteConfirm();
            playSound(UiSoundEvent.BUTTON_CLICK);
        } else if (keyCode == UiKeyCodes.KEY_ENTER) {
            executeDeleteCustomDef(pendingDeleteCustomDef, pendingDeleteCustomDefUsages, pendingDeleteCustomDefSnapshotPushed);
        }
        return true;
    }
}
