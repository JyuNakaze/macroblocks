package com.macroblocks.uicore.editor;

import com.macroblocks.uicore.canvas.Rect;
import com.macroblocks.uicore.input.UiKeyCodes;

/**
 * Pure Java 8 inline text input state machine supporting select-all-on-open
 * and live numeric validation.
 */
public final class InlineTextEditor {
    public interface CommitCallback {
        void onCommit(String newValue);
    }

    private boolean active;
    private Rect screenBounds;
    private StringBuilder buffer = new StringBuilder();
    private int cursor;
    private boolean numericOnly;
    private boolean selectAllPending;
    private boolean invalidInput;
    private String validationMessage = "";
    private CommitCallback onCommit;
    private long lastActivityMs;

    public void begin(Rect screenBounds, String initialText, boolean numericOnly, CommitCallback onCommit) {
        this.active = true;
        this.screenBounds = screenBounds;
        this.buffer = new StringBuilder(initialText == null ? "" : initialText);
        this.cursor = this.buffer.length();
        this.numericOnly = numericOnly;
        this.selectAllPending = this.buffer.length() > 0;
        this.onCommit = onCommit;
        this.lastActivityMs = System.currentTimeMillis();
        revalidate();
    }

    public void beginAtCursor(
            Rect screenBounds,
            String initialText,
            boolean numericOnly,
            int initialCursor,
            CommitCallback onCommit
    ) {
        this.active = true;
        this.screenBounds = screenBounds;
        this.buffer = new StringBuilder(initialText == null ? "" : initialText);
        this.cursor = Math.max(0, Math.min(this.buffer.length(), initialCursor));
        this.numericOnly = numericOnly;
        this.selectAllPending = false;
        this.onCommit = onCommit;
        this.lastActivityMs = System.currentTimeMillis();
        revalidate();
    }

    public void setCursor(int newCursor) {
        if (!active) {
            return;
        }
        this.cursor = Math.max(0, Math.min(buffer.length(), newCursor));
        this.selectAllPending = false;
        this.lastActivityMs = System.currentTimeMillis();
    }

    public void selectAll() {
        if (!active) {
            return;
        }
        this.cursor = buffer.length();
        this.selectAllPending = buffer.length() > 0;
        this.lastActivityMs = System.currentTimeMillis();
    }

    public void replaceAllText(String newText) {
        if (!active) {
            return;
        }
        this.buffer = new StringBuilder(newText == null ? "" : newText);
        this.cursor = this.buffer.length();
        this.selectAllPending = false;
        this.lastActivityMs = System.currentTimeMillis();
        revalidate();
    }

    public void replaceRange(int start, int end, String replacement) {
        if (!active) {
            return;
        }
        int len = buffer.length();
        int s = Math.max(0, Math.min(len, start));
        int e = Math.max(s, Math.min(len, end));
        String rep = replacement == null ? "" : replacement;
        buffer.replace(s, e, rep);
        this.cursor = s + rep.length();
        this.selectAllPending = false;
        this.lastActivityMs = System.currentTimeMillis();
        revalidate();
    }

    public boolean isCaretVisible() {
        if (!active) {
            return false;
        }
        long elapsed = System.currentTimeMillis() - lastActivityMs;
        if (elapsed < 500L) {
            return true;
        }
        return ((elapsed / 500L) % 2L) == 0L;
    }

    public boolean isActive() {
        return active;
    }

    public Rect getScreenBounds() {
        return screenBounds;
    }

    public void setScreenBounds(Rect screenBounds) {
        this.screenBounds = screenBounds;
    }

    public String getText() {
        return buffer.toString();
    }

    public int getCursor() {
        return cursor;
    }

    public boolean isNumericOnly() {
        return numericOnly;
    }

    public boolean isSelectAllPending() {
        return selectAllPending;
    }

    public boolean isInvalidInput() {
        return invalidInput;
    }

    public String getValidationMessage() {
        return validationMessage;
    }

    public void commit() {
        tryCommit();
    }

    public boolean tryCommit() {
        if (!active) {
            return true;
        }
        revalidate();
        if (numericOnly && invalidInput) {
            return false;
        }
        String result = buffer.toString();
        CommitCallback cb = onCommit;
        cancel();
        if (cb != null) {
            cb.onCommit(result);
        }
        return true;
    }

    public void cancel() {
        this.active = false;
        this.screenBounds = null;
        this.selectAllPending = false;
        this.invalidInput = false;
        this.validationMessage = "";
        this.onCommit = null;
    }

    public boolean handleKeyPressed(int keyCode) {
        if (!active) {
            return false;
        }
        this.lastActivityMs = System.currentTimeMillis();
        switch (keyCode) {
            case UiKeyCodes.KEY_ENTER:
            case UiKeyCodes.KEY_KP_ENTER:
                tryCommit();
                return true;
            case UiKeyCodes.KEY_ESCAPE:
                cancel();
                return true;
            case UiKeyCodes.KEY_BACKSPACE:
                if (selectAllPending) {
                    buffer.setLength(0);
                    cursor = 0;
                    selectAllPending = false;
                } else if (cursor > 0) {
                    buffer.deleteCharAt(cursor - 1);
                    cursor--;
                }
                revalidate();
                return true;
            case UiKeyCodes.KEY_DELETE:
                if (selectAllPending) {
                    buffer.setLength(0);
                    cursor = 0;
                    selectAllPending = false;
                } else if (cursor < buffer.length()) {
                    buffer.deleteCharAt(cursor);
                }
                revalidate();
                return true;
            case UiKeyCodes.KEY_LEFT:
                selectAllPending = false;
                if (cursor > 0) {
                    cursor--;
                }
                return true;
            case UiKeyCodes.KEY_RIGHT:
                selectAllPending = false;
                if (cursor < buffer.length()) {
                    cursor++;
                }
                return true;
            case UiKeyCodes.KEY_HOME:
                selectAllPending = false;
                cursor = 0;
                return true;
            case UiKeyCodes.KEY_END:
                selectAllPending = false;
                cursor = buffer.length();
                return true;
            default:
                return true;
        }
    }

    public boolean handleCharTyped(char ch) {
        if (!active) {
            return false;
        }
        if (ch < 0x20 || ch == 0x7F) {
            return false;
        }
        if (selectAllPending) {
            buffer.setLength(0);
            cursor = 0;
            selectAllPending = false;
        }
        buffer.insert(cursor, ch);
        cursor++;
        this.lastActivityMs = System.currentTimeMillis();
        revalidate();
        return true;
    }

    private void revalidate() {
        if (!numericOnly) {
            invalidInput = false;
            validationMessage = "";
            return;
        }
        String trimmed = buffer.toString().trim();
        if (trimmed.isEmpty() || "-".equals(trimmed) || ".".equals(trimmed) || "-.".equals(trimmed)) {
            invalidInput = true;
            validationMessage = "请输入合法数字";
            return;
        }
        try {
            double parsed = Double.parseDouble(trimmed);
            if (Double.isNaN(parsed) || Double.isInfinite(parsed)) {
                invalidInput = true;
                validationMessage = "数值超出有效范围";
            } else {
                invalidInput = false;
                validationMessage = "";
            }
        } catch (NumberFormatException e) {
            invalidInput = true;
            validationMessage = "请输入合法数字";
        }
    }
}
