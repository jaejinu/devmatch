package com.devmatch.domain.matching.dto;

/**
 * Breakdown of the four weighted sub-scores that make up a match score.
 * Exposed on the {@link MatchRecommendationResponse} so clients can explain the total.
 */
public record MatchScoreSnapshotDto(
    double techScore,
    double levelScore,
    double roleScore,
    double activityScore
) {
}
