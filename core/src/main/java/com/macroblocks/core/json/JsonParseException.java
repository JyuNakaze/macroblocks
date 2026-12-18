package com.macroblocks.core.json;

/**
 * Thrown when JSON input is syntactically invalid.
 */
public class JsonParseException extends RuntimeException {
    private final int line;
    private final int column;

    public JsonParseException(String message, int line, int column) {
        super(message + " (line " + line + ", col " + column + ")");
        this.line = line;
        this.column = column;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }
}
