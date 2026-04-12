package com.devmatch.domain.project.dto;

import com.devmatch.domain.user.Role;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ProjectRoleRequest(
    @NotNull Role role,
    @Min(1) int count,
    String description
) {
}
