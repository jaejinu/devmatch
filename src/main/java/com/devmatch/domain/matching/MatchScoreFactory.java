package com.devmatch.domain.matching;

import java.time.LocalDateTime;

/**
 * Static factory facade so callers outside the package can build {@link MatchScore}
 * without accessing the package-private domain factory directly.
 */
public final class MatchScoreFactory {

    private MatchScoreFactory() {
    }

    public static MatchScore create(Long userId,
                                    Long projectId,
                                    double score,
                                    double techScore,
                                    double levelScore,
                                    double roleScore,
                                    double activityScore,
                                    String reasons,
                                    LocalDateTime calculatedAt) {
        return MatchScore.create(userId, projectId, score,
            techScore, levelScore, roleScore, activityScore, reasons, calculatedAt);
    }
}
