package com.macroblocks.core.ir;

/**
 * Single segment inside a custom block's display signature (plain text label or parameter pill).
 */
public final class CustomBlockPart {
    public enum Kind {
        TEXT,
        PARAM
    }

    private final Kind kind;
    private final String text;

    public CustomBlockPart(Kind kind, String text) {
        this.kind = kind == null ? Kind.TEXT : kind;
        this.text = text == null ? "" : text;
    }

    public static CustomBlockPart text(String text) {
        return new CustomBlockPart(Kind.TEXT, text);
    }

    public static CustomBlockPart param(String name) {
        return new CustomBlockPart(Kind.PARAM, name);
    }

    public Kind getKind() {
        return kind;
    }

    public String getText() {
        return text;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof CustomBlockPart)) {
            return false;
        }
        CustomBlockPart other = (CustomBlockPart) obj;
        return kind == other.kind && text.equals(other.text);
    }

    @Override
    public int hashCode() {
        return 31 * kind.hashCode() + text.hashCode();
    }
}
