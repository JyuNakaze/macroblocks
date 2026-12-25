package com.macroblocks.uicore.editor;

/**
 * Immutable pure Java 8 suggestion item pairing a registry ID with its localized display name.
 */
public final class GameIdSuggestion {
    public final String id;
    public final String displayName;
    public final String categoryTag;

    public GameIdSuggestion(String id, String displayName, String categoryTag) {
        this.id = id == null ? "" : id;
        this.displayName = displayName == null ? "" : displayName;
        this.categoryTag = categoryTag == null ? "" : categoryTag;
    }
}
