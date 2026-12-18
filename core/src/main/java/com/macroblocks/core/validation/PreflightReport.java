package com.macroblocks.core.validation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable summary of preflight validation issues across a ScriptIr.
 */
public final class PreflightReport {
    private static final PreflightReport EMPTY = new PreflightReport(Collections.<ValidationIssue>emptyList());

    private final List<ValidationIssue> issues;

    public PreflightReport(List<ValidationIssue> issues) {
        this.issues = issues == null
                ? Collections.<ValidationIssue>emptyList()
                : Collections.unmodifiableList(new ArrayList<ValidationIssue>(issues));
    }

    public static PreflightReport empty() {
        return EMPTY;
    }

    public boolean isValid() {
        return issues.isEmpty();
    }

    public List<ValidationIssue> getIssues() {
        return issues;
    }

    public boolean hasBlockIssue(String blockId) {
        if (blockId == null || blockId.isEmpty()) {
            return false;
        }
        for (ValidationIssue issue : issues) {
            if (blockId.equals(issue.getBlockId())) {
                return true;
            }
        }
        return false;
    }

    public List<ValidationIssue> getIssuesForBlock(String blockId) {
        if (blockId == null || blockId.isEmpty()) {
            return Collections.emptyList();
        }
        List<ValidationIssue> result = new ArrayList<ValidationIssue>();
        for (ValidationIssue issue : issues) {
            if (blockId.equals(issue.getBlockId())) {
                result.add(issue);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
