package com.devmatch.domain.matching;

import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * Querydsl-based read side for {@link MatchScore}. Kept separate from the
 * {@code JpaRepository} so query assembly and paging stay explicit.
 */
@Repository
public class MatchScoreQueryRepository {

    private final JPAQueryFactory queryFactory;

    public MatchScoreQueryRepository(EntityManager em) {
        this.queryFactory = new JPAQueryFactory(em);
    }

    public List<MatchScore> topByUser(Long userId, int limit) {
        QMatchScore m = QMatchScore.matchScore;
        return queryFactory.selectFrom(m)
            .where(m.userId.eq(userId))
            .orderBy(m.score.desc(), m.projectId.desc())
            .limit(Math.max(1, limit))
            .fetch();
    }

    public List<MatchScore> topByProject(Long projectId, int limit) {
        QMatchScore m = QMatchScore.matchScore;
        return queryFactory.selectFrom(m)
            .where(m.projectId.eq(projectId))
            .orderBy(m.score.desc(), m.userId.desc())
            .limit(Math.max(1, limit))
            .fetch();
    }
}
