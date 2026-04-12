package com.devmatch.domain.project;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.project.dto.ProjectCreateRequest;
import com.devmatch.domain.project.dto.ProjectDetailResponse;
import com.devmatch.domain.project.dto.ProjectResponse;
import com.devmatch.domain.project.dto.ProjectRoleRequest;
import com.devmatch.domain.project.dto.ProjectUpdateRequest;
import com.devmatch.domain.project.event.ProjectCreatedEvent;
import com.devmatch.domain.project.event.ProjectRecruitingClosedEvent;
import com.devmatch.domain.techstack.TechStackRepository;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectQueryRepository projectQueryRepository;
    private final ProjectRoleRepository projectRoleRepository;
    private final ProjectApplicationRepository projectApplicationRepository;
    private final UserRepository userRepository;
    private final TechStackRepository techStackRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Optional<MatchingTrigger> matchingTrigger;

    @Transactional
    public ProjectDetailResponse create(Long hostUserId, ProjectCreateRequest req) {
        if (hostUserId == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        if (req == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "body required");
        }
        User host = userRepository.findById(hostUserId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "user not found: " + hostUserId));

        validateTechStackIds(req.techStackIds());

        Project project = projectRepository.save(ProjectFactory.create(
            host,
            req.title(),
            req.description(),
            req.category(),
            req.durationWeeks(),
            req.startDate(),
            req.techStackIds()
        ));

        List<ProjectRole> roles = List.of();
        if (req.roles() != null && !req.roles().isEmpty()) {
            roles = req.roles().stream()
                .map(r -> projectRoleRepository.save(
                    ProjectRoleFactory.create(project, r.role(), r.count(), r.description())))
                .toList();
        }

        eventPublisher.publishEvent(new ProjectCreatedEvent(project.getId(), host.getId()));
        triggerMatching(project.getId());

        return ProjectDetailResponse.of(project, roles);
    }

    @Transactional
    public ProjectDetailResponse update(Long hostUserId, Long projectId, ProjectUpdateRequest req) {
        Project project = loadOwned(hostUserId, projectId);
        if (req != null) {
            validateTechStackIds(req.techStackIds());
            project.updateDetails(
                req.title(),
                req.description(),
                req.category(),
                req.durationWeeks(),
                req.startDate(),
                req.techStackIds()
            );
        }
        triggerMatching(project.getId());
        List<ProjectRole> roles = projectRoleRepository.findAllByProject_Id(project.getId());
        return ProjectDetailResponse.of(project, roles);
    }

    @Transactional
    public void delete(Long hostUserId, Long projectId) {
        Project project = loadOwned(hostUserId, projectId);
        boolean hasAccepted = projectApplicationRepository
            .existsByProject_IdAndStatus(project.getId(), ApplicationStatus.ACCEPTED);
        if (hasAccepted) {
            throw new ApiException(ErrorCode.CONFLICT,
                "cannot delete project with accepted applications");
        }
        // remove dependent rows manually (no CASCADE declared at JPA level on inverse sides)
        projectApplicationRepository.findAllByProject_IdAndStatus(project.getId(), ApplicationStatus.PENDING)
            .forEach(projectApplicationRepository::delete);
        projectApplicationRepository.findAllByProject_IdAndStatus(project.getId(), ApplicationStatus.REJECTED)
            .forEach(projectApplicationRepository::delete);
        projectRoleRepository.findAllByProject_Id(project.getId())
            .forEach(projectRoleRepository::delete);
        projectRepository.delete(project);
    }

    public ProjectDetailResponse findDetail(Long projectId) {
        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                "project not found: " + projectId));
        List<ProjectRole> roles = projectRoleRepository.findAllByProject_Id(projectId);
        return ProjectDetailResponse.of(project, roles);
    }

    public Page<ProjectResponse> findList(Pageable pageable,
                                          ProjectStatus status,
                                          ProjectCategory category,
                                          Set<Long> techStackIds,
                                          String query) {
        return projectQueryRepository.search(status, category, techStackIds, query, pageable)
            .map(ProjectResponse::of);
    }

    @Transactional
    public ProjectDetailResponse closeRecruiting(Long hostUserId, Long projectId) {
        Project project = loadOwned(hostUserId, projectId);
        project.closeRecruiting();
        eventPublisher.publishEvent(new ProjectRecruitingClosedEvent(project.getId()));
        List<ProjectRole> roles = projectRoleRepository.findAllByProject_Id(project.getId());
        return ProjectDetailResponse.of(project, roles);
    }

    @Transactional
    public ProjectDetailResponse start(Long hostUserId, Long projectId) {
        Project project = loadOwned(hostUserId, projectId);
        project.startProject();
        List<ProjectRole> roles = projectRoleRepository.findAllByProject_Id(project.getId());
        return ProjectDetailResponse.of(project, roles);
    }

    @Transactional
    public ProjectDetailResponse complete(Long hostUserId, Long projectId) {
        Project project = loadOwned(hostUserId, projectId);
        project.completeProject();
        List<ProjectRole> roles = projectRoleRepository.findAllByProject_Id(project.getId());
        return ProjectDetailResponse.of(project, roles);
    }

    @Transactional
    public ProjectDetailResponse addRole(Long hostUserId, Long projectId, ProjectRoleRequest req) {
        Project project = loadOwned(hostUserId, projectId);
        if (req == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "role body required");
        }
        projectRoleRepository.save(
            ProjectRoleFactory.create(project, req.role(), req.count(), req.description()));
        triggerMatching(project.getId());
        return ProjectDetailResponse.of(project, projectRoleRepository.findAllByProject_Id(project.getId()));
    }

    private Project loadOwned(Long hostUserId, Long projectId) {
        if (hostUserId == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                "project not found: " + projectId));
        if (!project.isHostedBy(hostUserId)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "not project host");
        }
        return project;
    }

    private void validateTechStackIds(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        long found = techStackRepository.findAllByIdIn(ids).size();
        if (found != ids.size()) {
            throw new ApiException(ErrorCode.INVALID_REQUEST,
                "one or more techStackId not found");
        }
    }

    private void triggerMatching(Long projectId) {
        matchingTrigger.ifPresentOrElse(
            mt -> mt.recomputeForProject(projectId),
            () -> log.debug("MatchingTrigger not registered (P4 pending) — skip recompute for project {}", projectId)
        );
    }
}
