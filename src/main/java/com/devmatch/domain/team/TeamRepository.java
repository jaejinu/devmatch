package com.devmatch.domain.team;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findByProject_Id(Long projectId);

    boolean existsByProject_Id(Long projectId);
}
