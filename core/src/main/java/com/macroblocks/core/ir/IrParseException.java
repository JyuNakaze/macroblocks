package com.macroblocks.core.ir;

/**
 * Thrown when Script IR JSON fails validation or structural parsing.
 */
public class IrParseException extends RuntimeException {
    public IrParseException(String message) {
        super(message);
    }

    public IrParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
