package com.devmatch.domain.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devmatch.common.error.ApiException;
import com.devmatch.domain.project.dto.ApplicationResponse;
import com.devmatch.domain.project.dto.ApplicationSubmitRequest;
import com.devmatch.domain.project.event.ApplicationAcceptedEvent;
import com.devmatch.domain.project.event.ApplicationRejectedEvent;
import com.devmatch.domain.project.event.ApplicationSubmittedEvent;
import com.devmatch.domain.team.Team;
import com.devmatch.domain.team.TeamService;
import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class ProjectApplicationServiceTest {

    private final ProjectApplicationRepository applicationRepository = mock(ProjectApplicationRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final ProjectRoleRepository projectRoleRepository = mock(ProjectRoleRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TeamService teamService = mock(TeamService.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

    private final ProjectApplicationService service = new ProjectApplicationService(
        applicationRepository, projectRepository, projectRoleRepository,
        userRepository, teamService, publisher
    );

    private static void setId(Object entity, Long id) {
        try {
            Field f = entity.getClass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(entity, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static User user(Long id, String login) {
        User u = User.createFromGithub("gh-" + id, login, login + "@ex.com", null);
        setId(u, id);
        return u;
    }

    private Project recruitingProject(Long id, User host) {
        Project p = Project.create(host, "t", null, ProjectCategory.WEB, 1, null, null);
        setId(p, id);
        return p;
    }

    private ProjectRole role(Long id, Project p, int count) {
        ProjectRole r = ProjectRole.create(p, Role.BACKEND, count, null);
        setId(r, id);
        return r;
    }

    @Test
    void submit_happyPath_publishesEvent() {
        User host = user(1L, "host");
        User applicant = user(2L, "app");
        Project p = recruitingProject(10L, host);
        ProjectRole r = role(100L, p, 2);

        when(projectRepository.findById(10L)).thenReturn(Optional.of(p));
        when(projectRoleRepository.findByIdAndProject_Id(100L, 10L)).thenReturn(Optional.of(r));
        when(applicationRepository.existsByProject_IdAndApplicant_IdAndRole_IdAndStatusIn(
            eq(10L), eq(2L), eq(100L), any())).thenReturn(false);
        when(userRepository.findById(2L)).thenReturn(Optional.of(applicant));
        when(applicationRepository.save(any(ProjectApplication.class))).thenAnswer(inv -> {
            ProjectApplication a = inv.getArgument(0);
            setId(a, 500L);
            return a;
        });

        ApplicationResponse resp = service.submit(2L, 10L, new ApplicationSubmitRequest(100L, "hi"));

        assertThat(resp.status()).isEqualTo(ApplicationStatus.PENDING);
        assertThat(resp.id()).isEqualTo(500L);
        verify(publisher).publishEvent(any(ApplicationSubmittedEvent.class));
    }

    @Test
    void submit_rejectsHostSelfApply() {
        User host = user(1L, "host");
        Project p = recruitingProject(10L, host);
        ProjectRole r = role(100L, p, 2);
        when(projectRepository.findById(10L)).thenReturn(Optional.of(p));
        when(projectRoleRepository.findByIdAndProject_Id(100L, 10L)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> service.submit(1L, 10L, new ApplicationSubmitRequest(100L, "")))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("self-apply");
    }

    @Test
    void submit_rejectsDuplicate() {
        User host = user(1L, "host");
        User applicant = user(2L, "app");
        Project p = recruitingProject(10L, host);
        ProjectRole r = role(100L, p, 2);

        when(projectRepository.findById(10L)).thenReturn(Optional.of(p));
        when(projectRoleRepository.findByIdAndProject_Id(100L, 10L)).thenReturn(Optional.of(r));
        when(applicationRepository.existsByProject_IdAndApplicant_IdAndRole_IdAndStatusIn(
            eq(10L), eq(2L), eq(100L), any())).thenReturn(true);
        when(userRepository.findById(2L)).thenReturn(Optional.of(applicant));

        assertThatThrownBy(() -> service.submit(2L, 10L, new ApplicationSubmitRequest(100L, "")))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("already applied");
    }

    @Test
    void submit_rejectsWhenProjectNotRecruiting() {
        User host = user(1L, "host");
        Project p = recruitingProject(10L, host);
        p.closeRecruiting();
        when(projectRepository.findById(10L)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.submit(2L, 10L, new ApplicationSubmitRequest(100L, "")))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("not RECRUITING");
    }

    @Test
    void accept_incrementsRoleAndCallsTeamService() {
        User host = user(1L, "host");
        User applicant = user(2L, "app");
        Project p = recruitingProject(10L, host);
        ProjectRole r = role(100L, p, 2);
        ProjectApplication a = ProjectApplication.create(p, applicant, r, "m");
        setId(a, 500L);

        Team team = Team.create(p);
        setId(team, 888L);

        when(applicationRepository.findById(500L)).thenReturn(Optional.of(a));
        when(teamService.ensureTeamAndAdd(eq(p), eq(applicant), eq(Role.BACKEND))).thenReturn(team);

        ApplicationResponse resp = service.accept(1L, 500L);

        assertThat(resp.status()).isEqualTo(ApplicationStatus.ACCEPTED);
        assertThat(r.getFilled()).isEqualTo(1);
        verify(teamService).ensureTeamAndAdd(p, applicant, Role.BACKEND);
        verify(publisher).publishEvent(any(ApplicationAcceptedEvent.class));
    }

    @Test
    void accept_forbiddenForNonHost() {
        User host = user(1L, "host");
        User applicant = user(2L, "app");
        Project p = recruitingProject(10L, host);
        ProjectRole r = role(100L, p, 2);
        ProjectApplication a = ProjectApplication.create(p, applicant, r, "m");
        setId(a, 500L);
        when(applicationRepository.findById(500L)).thenReturn(Optional.of(a));

        assertThatThrownBy(() -> service.accept(999L, 500L))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("not project host");
        verify(teamService, never()).ensureTeamAndAdd(any(), any(), any());
    }

    @Test
    void reject_publishesRejectedEvent() {
        User host = user(1L, "host");
        User applicant = user(2L, "app");
        Project p = recruitingProject(10L, host);
        ProjectRole r = role(100L, p, 2);
        ProjectApplication a = ProjectApplication.create(p, applicant, r, "m");
        setId(a, 500L);
        when(applicationRepository.findById(500L)).thenReturn(Optional.of(a));

        ApplicationResponse resp = service.reject(1L, 500L);

        assertThat(resp.status()).isEqualTo(ApplicationStatus.REJECTED);
        verify(publisher).publishEvent(any(ApplicationRejectedEvent.class));
    }
}
