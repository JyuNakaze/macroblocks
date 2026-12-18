package com.macroblocks.core.json;

import java.util.Locale;

/**
 * Pure Java 8 pretty-printing RFC 8259 JSON writer.
 */
public final class JsonWriter {
    private final StringBuilder sb = new StringBuilder();
    private final String indentUnit;
    private int depth = 0;

    public JsonWriter() {
        this("  ");
    }

    public JsonWriter(String indentUnit) {
        this.indentUnit = indentUnit == null ? "  " : indentUnit;
    }

    public JsonWriter beginObject() {
        sb.append('{');
        depth++;
        return this;
    }

    public JsonWriter endObject(boolean hasEntries) {
        depth--;
        if (hasEntries) {
            newline();
        }
        sb.append('}');
        return this;
    }

    public JsonWriter beginArray() {
        sb.append('[');
        depth++;
        return this;
    }

    public JsonWriter endArray(boolean hasEntries) {
        depth--;
        if (hasEntries) {
            newline();
        }
        sb.append(']');
        return this;
    }

    public JsonWriter key(String name, boolean first) {
        if (!first) {
            sb.append(',');
        }
        newline();
        writeString(name);
        sb.append(": ");
        return this;
    }

    public JsonWriter arrayElement(boolean first) {
        if (!first) {
            sb.append(',');
        }
        newline();
        return this;
    }

    public JsonWriter writeString(String value) {
        if (value == null) {
            sb.append("null");
            return this;
        }
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
        return this;
    }

    public JsonWriter writeNumber(double value) {
        double clean = (Double.isNaN(value) || Double.isInfinite(value) || value == 0.0) ? 0.0 : value;
        if (clean == Math.rint(clean) && Math.abs(clean) < 1e15) {
            long asLong = (long) clean;
            // Keep clean decimal formatting for whole numbers or standard double output
            sb.append(asLong);
        } else {
            sb.append(clean);
        }
        return this;
    }

    public JsonWriter writeInt(int value) {
        sb.append(value);
        return this;
    }

    public JsonWriter writeBoolean(boolean value) {
        sb.append(value ? "true" : "false");
        return this;
    }

    public JsonWriter writeNull() {
        sb.append("null");
        return this;
    }

    private void newline() {
        sb.append('\n');
        for (int i = 0; i < depth; i++) {
            sb.append(indentUnit);
        }
    }

    @Override
    public String toString() {
        return sb.toString();
    }
}
