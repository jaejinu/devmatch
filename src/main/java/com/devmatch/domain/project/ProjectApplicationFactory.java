package com.devmatch.domain.project;

import com.devmatch.domain.user.User;

public final class ProjectApplicationFactory {

    private ProjectApplicationFactory() {
    }

    public static ProjectApplication create(Project project, User applicant, ProjectRole role, String message) {
        return ProjectApplication.create(project, applicant, role, message);
    }
}
