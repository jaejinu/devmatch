package com.devmatch.domain.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Set;
import org.junit.jupiter.api.Test;

class JaccardMatcherTest {

    @Test
    void bothEmpty_returnsZero() {
        assertThat(JaccardMatcher.jaccard(Set.of(), Set.of())).isEqualTo(0.0);
    }

    @Test
    void identicalSets_returnOne() {
        Set<Long> a = Set.of(1L, 2L, 3L);
        Set<Long> b = Set.of(1L, 2L, 3L);
        assertThat(JaccardMatcher.jaccard(a, b)).isEqualTo(1.0);
    }

    @Test
    void completelyDisjoint_returnsZero() {
        assertThat(JaccardMatcher.jaccard(Set.of(1L, 2L), Set.of(3L, 4L))).isEqualTo(0.0);
    }

    @Test
    void partialOverlap_returnsFractional() {
        Set<Long> a = Set.of(1L, 2L, 3L);
        Set<Long> b = Set.of(2L, 3L, 4L);
        // inter = 2, union = 4 -> 0.5
        assertThat(JaccardMatcher.jaccard(a, b)).isEqualTo(0.5, within(1e-9));
    }

    @Test
    void oneEmpty_otherNotEmpty_returnsZero() {
        assertThat(JaccardMatcher.jaccard(Set.of(), Set.of(1L, 2L))).isEqualTo(0.0);
        assertThat(JaccardMatcher.jaccard(Set.of(1L, 2L), Set.of())).isEqualTo(0.0);
    }

    @Test
    void nullInputs_returnZero() {
        assertThat(JaccardMatcher.jaccard(null, Set.of(1L))).isEqualTo(0.0);
        assertThat(JaccardMatcher.jaccard(Set.of(1L), null)).isEqualTo(0.0);
    }
}
