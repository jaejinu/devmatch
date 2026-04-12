package com.devmatch.domain.project;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.project.dto.ApplicationResponse;
import com.devmatch.domain.project.dto.ApplicationSubmitRequest;
import com.devmatch.domain.project.event.ApplicationAcceptedEvent;
import com.devmatch.domain.project.event.ApplicationRejectedEvent;
import com.devmatch.domain.project.event.ApplicationSubmittedEvent;
import com.devmatch.domain.team.Team;
import com.devmatch.domain.team.TeamService;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProjectApplicationService {

    private final ProjectApplicationRepository applicationRepository;
    private final ProjectRepository projectRepository;
    private final ProjectRoleRepository projectRoleRepository;
    private final UserRepository userRepository;
    private final TeamService teamService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public ApplicationResponse submit(Long applicantId, Long projectId, ApplicationSubmitRequest req) {
        if (applicantId == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        if (req == null || req.roleId() == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "roleId required");
        }

        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "project not found: " + projectId));

        if (project.getStatus() != ProjectStatus.RECRUITING) {
            throw new ApiException(ErrorCode.CONFLICT,
                "project is not RECRUITING; current=" + project.getStatus());
        }
        if (project.getHost() != null && applicantId.equals(project.getHost().getId())) {
            throw new ApiException(ErrorCode.CONFLICT, "host cannot self-apply");
        }

        ProjectRole role = projectRoleRepository.findByIdAndProject_Id(req.roleId(), project.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                "role not found: " + req.roleId()));
        if (!role.isOpen()) {
            throw new ApiException(ErrorCode.CONFLICT, "role is full");
        }

        boolean dup = applicationRepository.existsByProject_IdAndApplicant_IdAndRole_IdAndStatusIn(
            project.getId(), applicantId, role.getId(),
            EnumSet.of(ApplicationStatus.PENDING, ApplicationStatus.ACCEPTED));
        if (dup) {
            throw new ApiException(ErrorCode.CONFLICT, "already applied for this role");
        }

        User applicant = userRepository.findById(applicantId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "user not found: " + applicantId));

        ProjectApplication application = applicationRepository.save(
            ProjectApplicationFactory.create(project, applicant, role, req.message()));

        Long hostId = project.getHost() == null ? null : project.getHost().getId();
        eventPublisher.publishEvent(new ApplicationSubmittedEvent(
            application.getId(), project.getId(), applicantId, hostId));

        return ApplicationResponse.of(application);
    }

    @Transactional
    public ApplicationResponse accept(Long hostUserId, Long applicationId) {
        ProjectApplication application = loadForHostDecision(hostUserId, applicationId);
        Project project = application.getProject();
        ProjectRole role = application.getRole();

        application.accept();
        role.incrementFilled();

        Team team = teamService.ensureTeamAndAdd(project, application.getApplicant(), role.getRole());

        eventPublisher.publishEvent(new ApplicationAcceptedEvent(
            application.getId(), project.getId(), team.getId(), application.getApplicant().getId()));
        return ApplicationResponse.of(application);
    }

    @Transactional
    public ApplicationResponse reject(Long hostUserId, Long applicationId) {
        ProjectApplication application = loadForHostDecision(hostUserId, applicationId);
        application.reject();
        eventPublisher.publishEvent(new ApplicationRejectedEvent(
            application.getId(),
            application.getProject().getId(),
            application.getApplicant().getId()));
        return ApplicationResponse.of(application);
    }

    public Page<ApplicationResponse> listForProject(Long hostUserId, Long projectId, Pageable pageable) {
        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "project not found: " + projectId));
        if (!project.isHostedBy(hostUserId)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "not project host");
        }
        return applicationRepository.findAllByProject_Id(projectId, pageable)
            .map(ApplicationResponse::of);
    }

    public Page<ApplicationResponse> listForApplicant(Long applicantId, Pageable pageable) {
        if (applicantId == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        return applicationRepository.findAllByApplicant_Id(applicantId, pageable)
            .map(ApplicationResponse::of);
    }

    private ProjectApplication loadForHostDecision(Long hostUserId, Long applicationId) {
        if (hostUserId == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        ProjectApplication application = applicationRepository.findById(applicationId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                "application not found: " + applicationId));
        Project project = application.getProject();
        if (!project.isHostedBy(hostUserId)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "not project host");
        }
        return application;
    }
}
