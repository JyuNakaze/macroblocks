package com.macroblocks.core.security;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable security and cross-version compatibility scan report for a ScriptIr.
 */
public final class SecurityScanReport {
    private final String sourceMcVersion;
    private final String targetMcVersion;
    private final boolean versionMismatch;
    private final List<SecurityFinding> findings;

    public SecurityScanReport(
            String sourceMcVersion,
            String targetMcVersion,
            boolean versionMismatch,
            List<SecurityFinding> findings
    ) {
        this.sourceMcVersion = sourceMcVersion == null ? "" : sourceMcVersion;
        this.targetMcVersion = targetMcVersion == null ? "" : targetMcVersion;
        this.versionMismatch = versionMismatch;
        this.findings = findings == null
                ? Collections.<SecurityFinding>emptyList()
                : Collections.unmodifiableList(new ArrayList<SecurityFinding>(findings));
    }

    public boolean hasSensitiveBlocks() {
        return !findings.isEmpty();
    }

    public boolean hasVersionMismatch() {
        return versionMismatch;
    }

    public boolean requiresUserConfirmation() {
        return hasSensitiveBlocks() || versionMismatch;
    }

    public boolean isSafe() {
        return !requiresUserConfirmation();
    }

    public String getSourceMcVersion() {
        return sourceMcVersion;
    }

    public String getTargetMcVersion() {
        return targetMcVersion;
    }

    public List<SecurityFinding> getFindings() {
        return findings;
    }
}
