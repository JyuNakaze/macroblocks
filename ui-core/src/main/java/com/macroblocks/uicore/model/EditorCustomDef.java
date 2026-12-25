package com.macroblocks.uicore.model;

import com.macroblocks.core.ir.BlockNode;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockParam;
import com.macroblocks.core.ir.CustomBlockPart;
import com.macroblocks.core.value.ValueType;

import java.util.ArrayList;
import java.util.List;

/**
 * Mutable purple custom-instruction definition hat block placed on the editor canvas.
 */
public final class EditorCustomDef {
    private double x;
    private double y;
    private String name;
    private final List<CustomBlockPart> signatureParts = new ArrayList<CustomBlockPart>();
    private final List<EditorBlock> body = new ArrayList<EditorBlock>();

    public EditorCustomDef(double x, double y, String name, List<CustomBlockPart> signatureParts) {
        this.x = x;
        this.y = y;
        this.name = (name == null || name.trim().isEmpty()) ? "custom" : name.trim();
        if (signatureParts != null && !signatureParts.isEmpty()) {
            this.signatureParts.addAll(signatureParts);
        } else {
            this.signatureParts.add(CustomBlockPart.text(this.name));
        }
    }

    public static EditorCustomDef fromCustomBlockDef(CustomBlockDef def, double defaultX, double defaultY) {
        double px = def.hasCanvasPos() ? def.getCanvasX() : defaultX;
        double py = def.hasCanvasPos() ? def.getCanvasY() : defaultY;
        EditorCustomDef ed = new EditorCustomDef(px, py, def.getName(), def.getSignatureParts());
        ed.body.addAll(EditorBlock.fromBlockNodeList(def.getBody()));
        return ed;
    }

    public CustomBlockDef toCustomBlockDef() {
        List<CustomBlockParam> params = new ArrayList<CustomBlockParam>();
        for (CustomBlockPart part : signatureParts) {
            if (part.getKind() == CustomBlockPart.Kind.PARAM && !part.getText().trim().isEmpty()) {
                params.add(new CustomBlockParam(part.getText().trim(), ValueType.NUMBER));
            }
        }
        List<BlockNode> bodyNodes = new ArrayList<BlockNode>(body.size());
        for (EditorBlock b : body) {
            bodyNodes.add(b.toBlockNode());
        }
        return new CustomBlockDef(name, params, signatureParts, bodyNodes, x, y, true);
    }

    public EditorCustomDef deepCopy(boolean regenerateBlockIds) {
        EditorCustomDef copy = new EditorCustomDef(x, y, name, signatureParts);
        for (EditorBlock b : body) {
            copy.body.add(b.deepCopy(regenerateBlockIds));
        }
        return copy;
    }

    public List<String> getParamNames() {
        List<String> out = new ArrayList<String>();
        for (CustomBlockPart p : signatureParts) {
            if (p.getKind() == CustomBlockPart.Kind.PARAM && !p.getText().trim().isEmpty()) {
                out.add(p.getText().trim());
            }
        }
        return out;
    }

    public boolean hasParamName(String candidate) {
        if (candidate == null) {
            return false;
        }
        String trimmed = candidate.trim();
        for (CustomBlockPart p : signatureParts) {
            if (p.getKind() == CustomBlockPart.Kind.PARAM && trimmed.equals(p.getText().trim())) {
                return true;
            }
        }
        return false;
    }

    public boolean renameParam(int partIndex, String rawNewName) {
        if (partIndex < 0 || partIndex >= signatureParts.size() || rawNewName == null) {
            return false;
        }
        CustomBlockPart cur = signatureParts.get(partIndex);
        if (cur.getKind() != CustomBlockPart.Kind.PARAM) {
            return false;
        }
        String clean = rawNewName.trim().replace(' ', '_');
        if (clean.isEmpty()) {
            return false;
        }
        String oldName = cur.getText();
        if (clean.equals(oldName)) {
            return true;
        }
        for (int i = 0; i < signatureParts.size(); i++) {
            if (i != partIndex) {
                CustomBlockPart other = signatureParts.get(i);
                if (other.getKind() == CustomBlockPart.Kind.PARAM && clean.equals(other.getText().trim())) {
                    return false;
                }
            }
        }
        signatureParts.set(partIndex, CustomBlockPart.param(clean));
        renameLocalVarInBlocks(body, oldName, clean);
        return true;
    }

    private static void renameLocalVarInBlocks(List<EditorBlock> blocks, String oldName, String newName) {
        if (blocks == null) {
            return;
        }
        for (EditorBlock b : blocks) {
            if (oldName.equals(b.getVarName())) {
                b.setVarName(newName);
            }
            renameLocalVarInExpr(b.getCondition(), oldName, newName);
            renameLocalVarInExpr(b.getCountExpr(), oldName, newName);
            renameLocalVarInExpr(b.getFromExpr(), oldName, newName);
            renameLocalVarInExpr(b.getToExpr(), oldName, newName);
            renameLocalVarInExpr(b.getStepExpr(), oldName, newName);
            renameLocalVarInExpr(b.getTicksExpr(), oldName, newName);
            renameLocalVarInExpr(b.getSlotExpr(), oldName, newName);
            renameLocalVarInExpr(b.getToSlotExpr(), oldName, newName);
            renameLocalVarInExpr(b.getCountExpr(), oldName, newName);
            renameLocalVarInExpr(b.getRangeExpr(), oldName, newName);
            renameLocalVarInExpr(b.getTargetPosExpr(), oldName, newName);
            renameLocalVarInExpr(b.getYawExpr(), oldName, newName);
            renameLocalVarInExpr(b.getPitchExpr(), oldName, newName);
            renameLocalVarInExpr(b.getDurationTicksExpr(), oldName, newName);
            renameLocalVarInExpr(b.getVolumeExpr(), oldName, newName);
            renameLocalVarInExpr(b.getItemIdExpr(), oldName, newName);
            renameLocalVarInExpr(b.getValueExpr(), oldName, newName);
            renameLocalVarInExpr(b.getIndexExpr(), oldName, newName);
            for (EditorExpr arg : b.getArgs()) {
                renameLocalVarInExpr(arg, oldName, newName);
            }
            renameLocalVarInBlocks(b.getDoBlocks(), oldName, newName);
            renameLocalVarInBlocks(b.getElseBlocks(), oldName, newName);
        }
    }

    private static void renameLocalVarInExpr(EditorExpr expr, String oldName, String newName) {
        if (expr == null) {
            return;
        }
        switch (expr.getOp()) {
            case GET_VAR:
            case LIST_GET:
            case LIST_LENGTH:
                if (oldName.equals(expr.getName())) {
                    expr.setName(newName);
                }
                break;
            default:
                break;
        }
        renameLocalVarInExpr(expr.getLeft(), oldName, newName);
        renameLocalVarInExpr(expr.getRight(), oldName, newName);
        renameLocalVarInExpr(expr.getXExpr(), oldName, newName);
        renameLocalVarInExpr(expr.getYExpr(), oldName, newName);
        renameLocalVarInExpr(expr.getZExpr(), oldName, newName);
        renameLocalVarInExpr(expr.getIndexExpr(), oldName, newName);
        renameLocalVarInExpr(expr.getItemIdExpr(), oldName, newName);
        renameLocalVarInExpr(expr.getMaxDistanceExpr(), oldName, newName);
        for (EditorExpr p : expr.getParts()) {
            renameLocalVarInExpr(p, oldName, newName);
        }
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.trim().isEmpty()) {
            this.name = name.trim();
        }
    }

    public List<CustomBlockPart> getSignatureParts() {
        return signatureParts;
    }

    public List<EditorBlock> getBody() {
        return body;
    }
}
