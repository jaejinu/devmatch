package com.devmatch.domain.matching;

import com.devmatch.domain.matching.dto.MatchRecommendationResponse;
import java.util.List;

public interface MatchingService {

    /**
     * Top-N recommendations for the user. Serves from Redis if warm, falls back to DB
     * and re-caches on miss.
     */
    List<MatchRecommendationResponse> top(Long userId, int limit);

    /**
     * Single-pair score calculation. Upserts a {@link MatchScore} row and invalidates
     * the per-user cache. Returns the composite score.
     */
    double calculate(Long userId, Long projectId);

    /**
     * Recalculate every score row for the given user against all recruiting projects.
     * Used by the self-serve recompute endpoint.
     */
    void recomputeForUser(Long userId);

    /**
     * Recalculate scores for every candidate user against the given project. Called
     * from the {@link MatchingTriggerImpl} + event listeners, and from the batch job.
     */
    void recomputeForProject(Long projectId);
}
