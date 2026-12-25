package com.macroblocks.core.security;

/**
 * Sensitive operation detected by SecurityScanner inside an imported or loaded script.
 */
public final class SecurityFinding {
    public enum FindingKind {
        SEND_CHAT,
        RUN_COMMAND,
        DROP_ITEM,
        KEY_DROP,
        SESSION_DISCONNECT
    }

    public enum Severity {
        MEDIUM,
        HIGH,
        CRITICAL
    }

    private final FindingKind kind;
    private final Severity severity;
    private final String location;
    private final String blockId;
    private final String detail;

    public SecurityFinding(
            FindingKind kind,
            Severity severity,
            String location,
            String blockId,
            String detail
    ) {
        this.kind = kind;
        this.severity = severity;
        this.location = location == null ? "" : location;
        this.blockId = blockId == null ? "" : blockId;
        this.detail = detail == null ? "" : detail;
    }

    public FindingKind getKind() {
        return kind;
    }

    public Severity getSeverity() {
        return severity;
    }

    public String getLocation() {
        return location;
    }

    public String getBlockId() {
        return blockId;
    }

    public String getDetail() {
        return detail;
    }
}
