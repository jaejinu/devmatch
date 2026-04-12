package com.devmatch.domain.project;

import com.devmatch.domain.user.Role;

public final class ProjectRoleFactory {

    private ProjectRoleFactory() {
    }

    public static ProjectRole create(Project project, Role role, int count, String description) {
        return ProjectRole.create(project, role, count, description);
    }
}
