package com.devmatch.domain.project.dto;

import com.devmatch.domain.project.ProjectCategory;
import java.time.LocalDate;
import java.util.Set;

public record ProjectUpdateRequest(
    String title,
    String description,
    ProjectCategory category,
    Integer durationWeeks,
    LocalDate startDate,
    Set<Long> techStackIds
) {
}
