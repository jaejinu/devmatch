package com.devmatch.domain.project;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRoleRepository extends JpaRepository<ProjectRole, Long> {

    List<ProjectRole> findAllByProject_Id(Long projectId);

    Optional<ProjectRole> findByIdAndProject_Id(Long id, Long projectId);
}
