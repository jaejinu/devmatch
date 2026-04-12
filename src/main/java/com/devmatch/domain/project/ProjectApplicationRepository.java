package com.devmatch.domain.project;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectApplicationRepository extends JpaRepository<ProjectApplication, Long> {

    Optional<ProjectApplication> findByProject_IdAndApplicant_IdAndRole_Id(
        Long projectId, Long applicantId, Long roleId);

    Page<ProjectApplication> findAllByProject_Id(Long projectId, Pageable pageable);

    Page<ProjectApplication> findAllByApplicant_Id(Long applicantId, Pageable pageable);

    List<ProjectApplication> findAllByProject_IdAndStatus(Long projectId, ApplicationStatus status);

    boolean existsByProject_IdAndApplicant_IdAndRole_IdAndStatusIn(
        Long projectId, Long applicantId, Long roleId, java.util.Collection<ApplicationStatus> statuses);

    boolean existsByProject_IdAndStatus(Long projectId, ApplicationStatus status);
}
