package com.devmatch.domain.project.dto;

import com.devmatch.domain.project.ApplicationStatus;
import com.devmatch.domain.project.ProjectApplication;
import com.devmatch.domain.user.Role;

public record ApplicationResponse(
    Long id,
    Long projectId,
    Long applicantId,
    Long roleId,
    Role role,
    ApplicationStatus status,
    String message
) {

    public static ApplicationResponse of(ProjectApplication a) {
        return new ApplicationResponse(
            a.getId(),
            a.getProject() == null ? null : a.getProject().getId(),
            a.getApplicant() == null ? null : a.getApplicant().getId(),
            a.getRole() == null ? null : a.getRole().getId(),
            a.getRole() == null ? null : a.getRole().getRole(),
            a.getStatus(),
            a.getMessage()
        );
    }
}
