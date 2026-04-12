package com.devmatch.domain.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devmatch.common.error.ApiException;
import com.devmatch.domain.project.dto.ProjectCreateRequest;
import com.devmatch.domain.project.dto.ProjectDetailResponse;
import com.devmatch.domain.project.dto.ProjectRoleRequest;
import com.devmatch.domain.project.event.ProjectCreatedEvent;
import com.devmatch.domain.project.event.ProjectRecruitingClosedEvent;
import com.devmatch.domain.techstack.TechStackRepository;
import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class ProjectServiceTest {

    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final ProjectQueryRepository projectQueryRepository = mock(ProjectQueryRepository.class);
    private final ProjectRoleRepository projectRoleRepository = mock(ProjectRoleRepository.class);
    private final ProjectApplicationRepository applicationRepository = mock(ProjectApplicationRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TechStackRepository techStackRepository = mock(TechStackRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);

    private final ProjectService service = new ProjectService(
        projectRepository, projectQueryRepository, projectRoleRepository,
        applicationRepository, userRepository, techStackRepository, publisher,
        Optional.empty()
    );

    private static User userWithId(Long id) {
        User u = User.createFromGithub("gh-" + id, "u" + id, "u" + id + "@example.com", null);
        setId(u, id);
        return u;
    }

    private static void setId(Object entity, Long id) {
        try {
            Field f = entity.getClass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(entity, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void create_publishesEventAndReturnsDetail() {
        User host = userWithId(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(host));
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            setId(p, 99L);
            return p;
        });
        when(projectRoleRepository.save(any(ProjectRole.class))).thenAnswer(inv -> inv.getArgument(0));

        ProjectCreateRequest req = new ProjectCreateRequest(
            "Test", "desc", ProjectCategory.WEB, 8, null, Set.of(),
            List.of(new ProjectRoleRequest(Role.BACKEND, 2, "BE dev"))
        );
        ProjectDetailResponse resp = service.create(10L, req);

        assertThat(resp.id()).isEqualTo(99L);
        assertThat(resp.status()).isEqualTo(ProjectStatus.RECRUITING);
        assertThat(resp.roles()).hasSize(1);
        verify(publisher).publishEvent(any(ProjectCreatedEvent.class));
    }

    @Test
    void create_rejectsUnknownTechStacks() {
        User host = userWithId(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(host));
        when(techStackRepository.findAllByIdIn(any())).thenReturn(List.of()); // none of requested

        ProjectCreateRequest req = new ProjectCreateRequest(
            "Test", null, ProjectCategory.WEB, null, null, Set.of(1L, 2L), List.of()
        );

        assertThatThrownBy(() -> service.create(10L, req))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("techStackId not found");
    }

    @Test
    void closeRecruiting_enforcesHostAndPublishesEvent() {
        User host = userWithId(10L);
        Project p = Project.create(host, "t", null, ProjectCategory.WEB, 1, null, null);
        setId(p, 77L);
        when(projectRepository.findById(77L)).thenReturn(Optional.of(p));

        service.closeRecruiting(10L, 77L);

        assertThat(p.getStatus()).isEqualTo(ProjectStatus.CLOSED);
        verify(publisher).publishEvent(any(ProjectRecruitingClosedEvent.class));
    }

    @Test
    void closeRecruiting_forbiddenWhenNotHost() {
        User host = userWithId(10L);
        Project p = Project.create(host, "t", null, ProjectCategory.WEB, 1, null, null);
        setId(p, 77L);
        when(projectRepository.findById(77L)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> service.closeRecruiting(999L, 77L))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("not project host");
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    void start_transitionsRecruitingToInProgress() {
        User host = userWithId(1L);
        Project p = Project.create(host, "t", null, ProjectCategory.WEB, 1, null, null);
        setId(p, 1L);
        when(projectRepository.findById(1L)).thenReturn(Optional.of(p));

        service.start(1L, 1L);
        assertThat(p.getStatus()).isEqualTo(ProjectStatus.IN_PROGRESS);

        service.complete(1L, 1L);
        assertThat(p.getStatus()).isEqualTo(ProjectStatus.COMPLETED);
    }

    @Test
    void delete_refusesWhenAcceptedApplicationExists() {
        User host = userWithId(10L);
        Project p = Project.create(host, "t", null, ProjectCategory.WEB, 1, null, null);
        setId(p, 77L);
        when(projectRepository.findById(77L)).thenReturn(Optional.of(p));
        when(applicationRepository.existsByProject_IdAndStatus(77L, ApplicationStatus.ACCEPTED))
            .thenReturn(true);

        assertThatThrownBy(() -> service.delete(10L, 77L))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("accepted applications");
        verify(projectRepository, times(0)).delete(any());
    }
}
