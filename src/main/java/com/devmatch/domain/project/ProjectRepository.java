package com.devmatch.domain.project;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    Page<Project> findAllByStatus(ProjectStatus status, Pageable pageable);

    List<Project> findAllByStatus(ProjectStatus status);

    Page<Project> findAllByHost_Id(Long hostId, Pageable pageable);
}
