package com.macroblocks.core.validation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java 8 fuzzy matcher for Minecraft item/block registry IDs.
 */
public final class IdSuggestionMatcher {
    private static final class ScoredId {
        final String id;
        final int score;

        ScoredId(String id, int score) {
            this.id = id;
            this.score = score;
        }
    }

    private IdSuggestionMatcher() {
    }

    public static List<String> suggest(String query, Collection<String> candidates, int limit) {
        if (candidates == null || candidates.isEmpty() || limit <= 0) {
            return Collections.emptyList();
        }
        String normQuery = normalize(query);
        String queryPath = stripNamespace(normQuery);

        List<ScoredId> scored = new ArrayList<ScoredId>(candidates.size());
        for (String candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            String normCand = candidate.toLowerCase(Locale.ROOT);
            String candPath = stripNamespace(normCand);

            int score;
            if (normCand.equals(normQuery)) {
                score = 0;
            } else if (candPath.equals(queryPath) && !queryPath.isEmpty()) {
                score = 1;
            } else if (!queryPath.isEmpty() && candPath.contains(queryPath)) {
                score = 5 + (candPath.length() - queryPath.length());
            } else if (!normQuery.isEmpty() && normCand.contains(normQuery)) {
                score = 10 + (normCand.length() - normQuery.length());
            } else {
                int dist = levenshtein(queryPath, candPath);
                score = 50 + dist * 4 + Math.abs(candPath.length() - queryPath.length());
            }
            scored.add(new ScoredId(candidate, score));
        }

        Collections.sort(scored, new Comparator<ScoredId>() {
            @Override
            public int compare(ScoredId a, ScoredId b) {
                int cmp = Integer.compare(a.score, b.score);
                return cmp != 0 ? cmp : a.id.compareTo(b.id);
            }
        });

        int count = Math.min(limit, scored.size());
        List<String> result = new ArrayList<String>(count);
        for (int i = 0; i < count; i++) {
            result.add(scored.get(i).id);
        }
        return Collections.unmodifiableList(result);
    }

    private static String normalize(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private static String stripNamespace(String id) {
        int idx = id.indexOf(':');
        return idx >= 0 ? id.substring(idx + 1) : id;
    }

    private static int levenshtein(String a, String b) {
        int n = a.length();
        int m = b.length();
        if (n == 0) return m;
        if (m == 0) return n;

        int[] prev = new int[m + 1];
        int[] curr = new int[m + 1];
        for (int j = 0; j <= m; j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= n; i++) {
            curr[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                int cost = (ca == b.charAt(j - 1)) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[m];
    }
}
