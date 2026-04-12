package com.devmatch.domain.project.dto;

import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectStatus;
import java.time.LocalDate;
import java.util.Set;

/**
 * 목록 응답 (경량). 역할/팀 세부 정보 제외.
 */
public record ProjectResponse(
    Long id,
    Long hostId,
    String title,
    String description,
    ProjectStatus status,
    ProjectCategory category,
    Integer durationWeeks,
    LocalDate startDate,
    Set<Long> techStackIds
) {

    public static ProjectResponse of(Project p) {
        return new ProjectResponse(
            p.getId(),
            p.getHost() == null ? null : p.getHost().getId(),
            p.getTitle(),
            p.getDescription(),
            p.getStatus(),
            p.getCategory(),
            p.getDurationWeeks(),
            p.getStartDate(),
            p.getTechStackIds()
        );
    }
}
