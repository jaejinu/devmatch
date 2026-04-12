package com.devmatch.domain.project.dto;

import com.devmatch.domain.project.ProjectRole;
import com.devmatch.domain.user.Role;

public record ProjectRoleResponse(
    Long id,
    Role role,
    int count,
    int filled,
    String description
) {

    public static ProjectRoleResponse of(ProjectRole pr) {
        return new ProjectRoleResponse(
            pr.getId(),
            pr.getRole(),
            pr.getCount(),
            pr.getFilled(),
            pr.getDescription()
        );
    }
}
