package com.macroblocks.uicore.canvas;

import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.InfoCatalog;
import com.macroblocks.uicore.editor.GameIdCategory;
import com.macroblocks.uicore.model.EditorBlock;
import com.macroblocks.uicore.model.EditorCustomDef;
import com.macroblocks.uicore.model.EditorExpr;
import com.macroblocks.uicore.model.EditorThread;

import java.util.Collections;
import java.util.List;

/**
 * Interactive parameter chip or expression slot inside a rendered Hat, Statement, or Expression block.
 */
public final class ParamSlot {
    public enum ParamKind {
        TEXT,
        NUMBER,
        ENUM_CYCLE,
        BOOL_TOGGLE,
        DROPDOWN,
        KEY_CAPTURE,
        EXPR_SLOT,
        VAR_SLOT,
        LOCAL_VAR_SOURCE,
        COMPACT_ACTION
    }

    public enum SlotShape {
        RECT,
        CAPSULE,
        DIAMOND
    }

    public interface StringGetter {
        String get();
    }

    public interface StringSetter {
        void set(String value);
    }

    public interface ExprGetter {
        EditorExpr get();
    }

    public interface ExprSetter {
        void set(EditorExpr expr);
    }

    public interface ActionCallback {
        void run();
    }

    private final Rect bounds;
    private final ParamKind kind;
    private final SlotShape slotShape;
    private final boolean acceptsAnyExpr;
    private final boolean listVarOnly;
    private final EditorThread ownerThread;
    private final EditorBlock ownerBlock;
    private final EditorCustomDef ownerCustomDef;
    private final EditorExpr parentExpr;
    private final int slotIndexInOwner;
    private final boolean editingLive;
    private final StringGetter textGetter;
    private final StringSetter textSetter;
    private final ExprGetter exprGetter;
    private final ExprSetter exprSetter;
    private final ActionCallback cycleOrToggle;
    private final List<InfoCatalog.Option> dropdownOptions;
    private final InfoCatalog.BadgeKind badgeKind;
    private final GameIdCategory gameIdCategory;

    public ParamSlot(
            Rect bounds,
            ParamKind kind,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            StringGetter textGetter,
            StringSetter textSetter,
            ExprGetter exprGetter,
            ExprSetter exprSetter,
            ActionCallback cycleOrToggle
    ) {
        this(
                bounds,
                kind,
                (kind == ParamKind.EXPR_SLOT || kind == ParamKind.VAR_SLOT) ? SlotShape.CAPSULE : SlotShape.RECT,
                false,
                false,
                ownerThread,
                ownerBlock,
                textGetter,
                textSetter,
                exprGetter,
                exprSetter,
                cycleOrToggle
        );
    }

    public ParamSlot(
            Rect bounds,
            ParamKind kind,
            SlotShape slotShape,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            StringGetter textGetter,
            StringSetter textSetter,
            ExprGetter exprGetter,
            ExprSetter exprSetter,
            ActionCallback cycleOrToggle
    ) {
        this(
                bounds,
                kind,
                slotShape,
                false,
                false,
                ownerThread,
                ownerBlock,
                textGetter,
                textSetter,
                exprGetter,
                exprSetter,
                cycleOrToggle
        );
    }

    public ParamSlot(
            Rect bounds,
            ParamKind kind,
            SlotShape slotShape,
            boolean acceptsAnyExpr,
            boolean listVarOnly,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            StringGetter textGetter,
            StringSetter textSetter,
            ExprGetter exprGetter,
            ExprSetter exprSetter,
            ActionCallback cycleOrToggle
    ) {
        this(
                bounds,
                kind,
                slotShape,
                acceptsAnyExpr,
                listVarOnly,
                ownerThread,
                ownerBlock,
                null,
                -1,
                false,
                textGetter,
                textSetter,
                exprGetter,
                exprSetter,
                cycleOrToggle
        );
    }

    public ParamSlot(
            Rect bounds,
            ParamKind kind,
            SlotShape slotShape,
            boolean acceptsAnyExpr,
            boolean listVarOnly,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            EditorExpr parentExpr,
            int slotIndexInOwner,
            boolean editingLive,
            StringGetter textGetter,
            StringSetter textSetter,
            ExprGetter exprGetter,
            ExprSetter exprSetter,
            ActionCallback cycleOrToggle
    ) {
        this(
                bounds,
                kind,
                slotShape,
                acceptsAnyExpr,
                listVarOnly,
                ownerThread,
                ownerBlock,
                parentExpr,
                slotIndexInOwner,
                editingLive,
                textGetter,
                textSetter,
                exprGetter,
                exprSetter,
                cycleOrToggle,
                Collections.<InfoCatalog.Option>emptyList(),
                InfoCatalog.BadgeKind.ENUM
        );
    }

    public ParamSlot(
            Rect bounds,
            ParamKind kind,
            SlotShape slotShape,
            boolean acceptsAnyExpr,
            boolean listVarOnly,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            EditorExpr parentExpr,
            int slotIndexInOwner,
            boolean editingLive,
            StringGetter textGetter,
            StringSetter textSetter,
            ExprGetter exprGetter,
            ExprSetter exprSetter,
            ActionCallback cycleOrToggle,
            List<InfoCatalog.Option> dropdownOptions,
            InfoCatalog.BadgeKind badgeKind
    ) {
        this(
                bounds,
                kind,
                slotShape,
                acceptsAnyExpr,
                listVarOnly,
                ownerThread,
                ownerBlock,
                parentExpr,
                slotIndexInOwner,
                editingLive,
                textGetter,
                textSetter,
                exprGetter,
                exprSetter,
                cycleOrToggle,
                dropdownOptions,
                badgeKind,
                GameIdCategory.NONE
        );
    }

    public ParamSlot(
            Rect bounds,
            ParamKind kind,
            SlotShape slotShape,
            boolean acceptsAnyExpr,
            boolean listVarOnly,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            EditorExpr parentExpr,
            int slotIndexInOwner,
            boolean editingLive,
            StringGetter textGetter,
            StringSetter textSetter,
            ExprGetter exprGetter,
            ExprSetter exprSetter,
            ActionCallback cycleOrToggle,
            List<InfoCatalog.Option> dropdownOptions,
            InfoCatalog.BadgeKind badgeKind,
            GameIdCategory gameIdCategory
    ) {
        this(
                bounds, kind, slotShape, acceptsAnyExpr, listVarOnly,
                ownerThread, ownerBlock, null, parentExpr, slotIndexInOwner, editingLive,
                textGetter, textSetter, exprGetter, exprSetter, cycleOrToggle,
                dropdownOptions, badgeKind, gameIdCategory
        );
    }

    public ParamSlot(
            Rect bounds,
            ParamKind kind,
            SlotShape slotShape,
            boolean acceptsAnyExpr,
            boolean listVarOnly,
            EditorThread ownerThread,
            EditorBlock ownerBlock,
            EditorCustomDef ownerCustomDef,
            EditorExpr parentExpr,
            int slotIndexInOwner,
            boolean editingLive,
            StringGetter textGetter,
            StringSetter textSetter,
            ExprGetter exprGetter,
            ExprSetter exprSetter,
            ActionCallback cycleOrToggle,
            List<InfoCatalog.Option> dropdownOptions,
            InfoCatalog.BadgeKind badgeKind,
            GameIdCategory gameIdCategory
    ) {
        this.bounds = bounds;
        this.kind = kind;
        this.slotShape = slotShape == null ? SlotShape.RECT : slotShape;
        this.acceptsAnyExpr = acceptsAnyExpr;
        this.listVarOnly = listVarOnly;
        this.ownerThread = ownerThread;
        this.ownerBlock = ownerBlock;
        this.ownerCustomDef = ownerCustomDef;
        this.parentExpr = parentExpr;
        this.slotIndexInOwner = slotIndexInOwner;
        this.editingLive = editingLive;
        this.textGetter = textGetter;
        this.textSetter = textSetter;
        this.exprGetter = exprGetter;
        this.exprSetter = exprSetter;
        this.cycleOrToggle = cycleOrToggle;
        this.dropdownOptions = dropdownOptions == null ? Collections.<InfoCatalog.Option>emptyList() : dropdownOptions;
        this.badgeKind = badgeKind == null ? InfoCatalog.BadgeKind.ENUM : badgeKind;
        this.gameIdCategory = gameIdCategory == null ? GameIdCategory.NONE : gameIdCategory;
    }

    public Rect getBounds() {
        return bounds;
    }

    public ParamKind getKind() {
        return kind;
    }

    public SlotShape getSlotShape() {
        return slotShape;
    }

    public boolean isAcceptsAnyExpr() {
        return acceptsAnyExpr;
    }

    public boolean isListVarOnly() {
        return listVarOnly;
    }

    public boolean acceptsExpr(EditorExpr candidate) {
        if (candidate == null) {
            return false;
        }
        if (kind == ParamKind.VAR_SLOT) {
            return candidate.getOp() == ExprOp.GET_VAR;
        }
        if (kind != ParamKind.EXPR_SLOT) {
            return false;
        }
        if (acceptsAnyExpr || candidate.getOp() == ExprOp.GET_VAR) {
            return true;
        }
        if (slotShape == SlotShape.DIAMOND) {
            return candidate.isBooleanExpr();
        }
        if (slotShape == SlotShape.CAPSULE) {
            return !candidate.isBooleanExpr();
        }
        return true;
    }

    public EditorThread getOwnerThread() {
        return ownerThread;
    }

    public EditorBlock getOwnerBlock() {
        return ownerBlock;
    }

    public EditorCustomDef getOwnerCustomDef() {
        return ownerCustomDef;
    }

    public EditorExpr getParentExpr() {
        return parentExpr;
    }

    public int getSlotIndexInOwner() {
        return slotIndexInOwner;
    }

    public boolean isEditingLive() {
        return editingLive;
    }

    public String getTextValue() {
        return textGetter != null ? textGetter.get() : "";
    }

    public void setTextValue(String val) {
        if (textSetter != null) {
            textSetter.set(val);
        }
    }

    public EditorExpr getExprValue() {
        return exprGetter != null ? exprGetter.get() : null;
    }

    public void setExprValue(EditorExpr expr) {
        if (exprSetter != null) {
            exprSetter.set(expr);
        }
    }

    public void triggerCycleOrToggle() {
        if (cycleOrToggle != null) {
            cycleOrToggle.run();
        }
    }

    public List<InfoCatalog.Option> getDropdownOptions() {
        return dropdownOptions;
    }

    public InfoCatalog.BadgeKind getBadgeKind() {
        return badgeKind;
    }

    public GameIdCategory getGameIdCategory() {
        return gameIdCategory;
    }
}
