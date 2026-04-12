package com.devmatch.domain.matching;

import java.util.Set;

/**
 * Pure-function Jaccard similarity helper. Extracted so it can be unit tested
 * without Spring context or database.
 */
public final class JaccardMatcher {

    private JaccardMatcher() {
    }

    /**
     * Jaccard index {@code |A ∩ B| / |A ∪ B|}.
     * Both sets empty → 0.0 (no information to judge similarity — treat as no match).
     */
    public static double jaccard(Set<Long> a, Set<Long> b) {
        if (a == null || b == null) {
            return 0.0;
        }
        if (a.isEmpty() && b.isEmpty()) {
            return 0.0;
        }
        long inter = a.stream().filter(b::contains).count();
        long union = (long) a.size() + (long) b.size() - inter;
        return union == 0 ? 0.0 : (double) inter / (double) union;
    }
}
