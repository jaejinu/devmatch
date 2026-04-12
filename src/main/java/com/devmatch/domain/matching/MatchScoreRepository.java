package com.devmatch.domain.matching;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchScoreRepository extends JpaRepository<MatchScore, Long> {

    Optional<MatchScore> findByUserIdAndProjectId(Long userId, Long projectId);

    List<MatchScore> findAllByProjectId(Long projectId);

    List<MatchScore> findAllByUserId(Long userId);

    void deleteByProjectId(Long projectId);
}
