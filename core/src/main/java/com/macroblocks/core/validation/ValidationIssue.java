package com.macroblocks.core.validation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Single preflight validation error detected in a ScriptIr.
 */
public final class ValidationIssue {
    public enum IssueKind {
        UNKNOWN_ITEM_ID,
        UNKNOWN_BLOCK_ID,
        UNKNOWN_CUSTOM_BLOCK,
        INVALID_COMMAND_SYNTAX
    }

    private final IssueKind kind;
    private final String location;
    private final String blockId;
    private final String invalidValue;
    private final String message;
    private final List<String> suggestions;

    public ValidationIssue(
            IssueKind kind,
            String location,
            String blockId,
            String invalidValue,
            String message,
            List<String> suggestions
    ) {
        this.kind = kind;
        this.location = location == null ? "" : location;
        this.blockId = blockId == null ? "" : blockId;
        this.invalidValue = invalidValue == null ? "" : invalidValue;
        this.message = message == null ? "" : message;
        this.suggestions = suggestions == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<String>(suggestions));
    }

    public IssueKind getKind() {
        return kind;
    }

    public String getLocation() {
        return location;
    }

    public String getBlockId() {
        return blockId;
    }

    public String getInvalidValue() {
        return invalidValue;
    }

    public String getMessage() {
        return message;
    }

    public List<String> getSuggestions() {
        return suggestions;
    }
}
