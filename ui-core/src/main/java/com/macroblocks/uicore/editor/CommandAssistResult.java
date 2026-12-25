package com.macroblocks.uicore.editor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure Java 8 result container for live command autocomplete, usage hints, and syntax diagnostics.
 */
public final class CommandAssistResult {
    public static final class Suggestion {
        public final String text;
        public final String tooltip;
        public final int replaceStart;
        public final int replaceEnd;

        public Suggestion(String text, String tooltip, int replaceStart, int replaceEnd) {
            this.text = text == null ? "" : text;
            this.tooltip = tooltip == null ? "" : tooltip;
            this.replaceStart = Math.max(0, replaceStart);
            this.replaceEnd = Math.max(this.replaceStart, replaceEnd);
        }
    }

    public static final CommandAssistResult EMPTY =
            new CommandAssistResult(Collections.<Suggestion>emptyList(), "", "", 0);

    public final List<Suggestion> suggestions;
    public final String usageHint;
    public final String errorMessage;
    public final int errorStart;

    public CommandAssistResult(
            List<Suggestion> suggestions,
            String usageHint,
            String errorMessage,
            int errorStart
    ) {
        this.suggestions = suggestions == null || suggestions.isEmpty()
                ? Collections.<Suggestion>emptyList()
                : Collections.unmodifiableList(new ArrayList<Suggestion>(suggestions));
        this.usageHint = usageHint == null ? "" : usageHint;
        this.errorMessage = errorMessage == null ? "" : errorMessage;
        this.errorStart = Math.max(0, errorStart);
    }

    public boolean hasError() {
        return !errorMessage.isEmpty();
    }
}
