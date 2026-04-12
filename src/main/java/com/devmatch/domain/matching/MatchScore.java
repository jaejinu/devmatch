package com.devmatch.domain.matching;

import com.devmatch.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 사용자-프로젝트 매칭 점수. Jaccard 기반 techScore 를 포함한 네 가지 세부 점수의
 * 가중합을 저장한다. 역참조가 없으므로 FK 는 두지 않는다.
 */
@Getter
@Entity
@Table(
    name = "match_scores",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_match_scores_user_project",
        columnNames = {"user_id", "project_id"}
    ),
    indexes = {
        @Index(name = "idx_match_scores_user_score", columnList = "user_id,score"),
        @Index(name = "idx_match_scores_project_score", columnList = "project_id,score")
    }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MatchScore extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "score", nullable = false)
    private double score;

    @Column(name = "tech_score", nullable = false)
    private double techScore;

    @Column(name = "level_score", nullable = false)
    private double levelScore;

    @Column(name = "role_score", nullable = false)
    private double roleScore;

    @Column(name = "activity_score", nullable = false)
    private double activityScore;

    @Column(name = "reasons", length = 1000)
    private String reasons;

    @Column(name = "calculated_at", nullable = false)
    private LocalDateTime calculatedAt;

    /**
     * Domain-level factory preferred over direct construction so immutable invariants
     * (non-null userId/projectId, clamped scores) stay in one place.
     */
    static MatchScore create(Long userId,
                             Long projectId,
                             double score,
                             double techScore,
                             double levelScore,
                             double roleScore,
                             double activityScore,
                             String reasons,
                             LocalDateTime calculatedAt) {
        MatchScore m = new MatchScore();
        m.userId = userId;
        m.projectId = projectId;
        m.score = score;
        m.techScore = techScore;
        m.levelScore = levelScore;
        m.roleScore = roleScore;
        m.activityScore = activityScore;
        m.reasons = reasons;
        m.calculatedAt = calculatedAt;
        return m;
    }

    /**
     * Upsert target — reuse an existing row so the UNIQUE(user_id, project_id) constraint
     * isn't tripped by recomputation.
     */
    void updateScores(double score,
                      double techScore,
                      double levelScore,
                      double roleScore,
                      double activityScore,
                      String reasons,
                      LocalDateTime calculatedAt) {
        this.score = score;
        this.techScore = techScore;
        this.levelScore = levelScore;
        this.roleScore = roleScore;
        this.activityScore = activityScore;
        this.reasons = reasons;
        this.calculatedAt = calculatedAt;
    }
}
