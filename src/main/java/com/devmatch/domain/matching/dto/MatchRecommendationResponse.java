package com.devmatch.domain.matching.dto;

import com.devmatch.domain.matching.MatchScore;
import java.time.LocalDateTime;

/**
 * Top-level matching recommendation payload returned from
 * {@code GET /api/me/recommendations}. Serialised into Redis as JSON.
 */
public record MatchRecommendationResponse(
    Long projectId,
    double score,
    MatchScoreSnapshotDto breakdown,
    String reasons,
    LocalDateTime calculatedAt
) {

    public static MatchRecommendationResponse of(MatchScore m) {
        return new MatchRecommendationResponse(
            m.getProjectId(),
            m.getScore(),
            new MatchScoreSnapshotDto(
                m.getTechScore(),
                m.getLevelScore(),
                m.getRoleScore(),
                m.getActivityScore()
            ),
            m.getReasons(),
            m.getCalculatedAt()
        );
    }
}
