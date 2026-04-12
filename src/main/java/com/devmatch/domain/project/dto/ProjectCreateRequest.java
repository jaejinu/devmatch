package com.devmatch.domain.project.dto;

import com.devmatch.domain.project.ProjectCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

public record ProjectCreateRequest(
    @NotBlank String title,
    String description,
    @NotNull ProjectCategory category,
    Integer durationWeeks,
    LocalDate startDate,
    Set<Long> techStackIds,
    @Valid List<ProjectRoleRequest> roles
) {
}
