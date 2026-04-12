package com.devmatch.domain.project.dto;

import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectRole;
import com.devmatch.domain.project.ProjectStatus;
import com.devmatch.domain.user.dto.UserSummaryResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public record ProjectDetailResponse(
    Long id,
    UserSummaryResponse host,
    String title,
    String description,
    ProjectStatus status,
    ProjectCategory category,
    Integer durationWeeks,
    LocalDate startDate,
    Set<Long> techStackIds,
    List<ProjectRoleResponse> roles
) {

    public static ProjectDetailResponse of(Project p, List<ProjectRole> roles) {
        return new ProjectDetailResponse(
            p.getId(),
            p.getHost() == null ? null : UserSummaryResponse.of(p.getHost()),
            p.getTitle(),
            p.getDescription(),
            p.getStatus(),
            p.getCategory(),
            p.getDurationWeeks(),
            p.getStartDate(),
            p.getTechStackIds(),
            roles.stream().map(ProjectRoleResponse::of).toList()
        );
    }
}
