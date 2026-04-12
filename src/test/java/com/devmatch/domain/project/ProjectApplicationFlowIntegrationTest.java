package com.devmatch.domain.project;

import static org.assertj.core.api.Assertions.assertThat;

import com.devmatch.domain.project.dto.ApplicationSubmitRequest;
import com.devmatch.domain.project.dto.ProjectCreateRequest;
import com.devmatch.domain.project.dto.ProjectDetailResponse;
import com.devmatch.domain.project.dto.ProjectRoleRequest;
import com.devmatch.domain.project.dto.ProjectRoleResponse;
import com.devmatch.domain.project.event.ApplicationAcceptedEvent;
import com.devmatch.domain.project.event.ApplicationSubmittedEvent;
import com.devmatch.domain.project.event.ProjectCreatedEvent;
import com.devmatch.domain.team.TeamMemberRepository;
import com.devmatch.domain.team.TeamRepository;
import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * P3 end-to-end: host registers -> creates project with role -> applicant submits ->
 * host accepts -> Team auto-created with 1 member. EventLog consumes all event records
 * to prove publisher/listener wiring.
 */
@Testcontainers
@SpringBootTest(
    classes = {com.devmatch.DevMatchApplication.class,
        ProjectApplicationFlowIntegrationTest.TestListeners.class},
    properties = {
        "spring.profiles.active=test",
        "spring.autoconfigure.exclude=" +
            "org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchClientAutoConfiguration," +
            "org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchRestClientAutoConfiguration," +
            "org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchDataAutoConfiguration," +
            "org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchRepositoriesAutoConfiguration"
    }
)
class ProjectApplicationFlowIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("devmatch").withUsername("devmatch").withPassword("devmatch");

    @Container
    @SuppressWarnings("resource")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
        .withExposedPorts(6379);

    static {
        POSTGRES.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("app.jwt.secret", () -> "test-secret-value-that-is-long-enough-32-chars!!");
        registry.add("spring.security.oauth2.client.registration.github.client-id", () -> "test-client-id");
        registry.add("spring.security.oauth2.client.registration.github.client-secret", () -> "test-client-secret");
    }

    @Autowired UserRepository userRepository;
    @Autowired ProjectService projectService;
    @Autowired ProjectApplicationService applicationService;
    @Autowired TeamRepository teamRepository;
    @Autowired TeamMemberRepository teamMemberRepository;
    @Autowired EventLog eventLog;

    @Test
    void endToEnd_submit_accept_teamCreated_eventsPublished() {
        eventLog.clear();
        String ts = String.valueOf(System.nanoTime());
        User host = userRepository.save(User.createFromGithub("gh-host-" + ts,
            "host-" + ts, "host-" + ts + "@ex.com", null));
        User applicant = userRepository.save(User.createFromGithub("gh-app-" + ts,
            "app-" + ts, "app-" + ts + "@ex.com", null));

        ProjectDetailResponse created = projectService.create(host.getId(),
            new ProjectCreateRequest(
                "DevMatch e2e " + ts, "desc", ProjectCategory.WEB, 8, null, Set.of(),
                List.of(new ProjectRoleRequest(Role.BACKEND, 2, "BE dev"))));

        assertThat(created.status()).isEqualTo(ProjectStatus.RECRUITING);
        assertThat(created.roles()).hasSize(1);
        Long roleId = created.roles().stream().map(ProjectRoleResponse::id).findFirst().orElseThrow();

        var submitted = applicationService.submit(applicant.getId(), created.id(),
            new ApplicationSubmitRequest(roleId, "pick me"));
        assertThat(submitted.status()).isEqualTo(ApplicationStatus.PENDING);

        var accepted = applicationService.accept(host.getId(), submitted.id());
        assertThat(accepted.status()).isEqualTo(ApplicationStatus.ACCEPTED);

        var team = teamRepository.findByProject_Id(created.id()).orElseThrow();
        var members = teamMemberRepository.findAllByTeam_Id(team.getId());
        assertThat(members).hasSize(1);
        assertThat(members.get(0).getUser().getId()).isEqualTo(applicant.getId());

        // listener-based proof: each event fired at least once in this method
        List<Object> events = eventLog.snapshot();
        assertThat(events).anyMatch(e -> e instanceof ProjectCreatedEvent pc
            && pc.projectId().equals(created.id()));
        assertThat(events).anyMatch(e -> e instanceof ApplicationSubmittedEvent as
            && as.applicationId().equals(submitted.id()));
        assertThat(events).anyMatch(e -> e instanceof ApplicationAcceptedEvent aa
            && aa.applicationId().equals(submitted.id())
            && aa.teamId().equals(team.getId()));
    }

    @TestConfiguration
    static class TestListeners {
        @Bean
        EventLog eventLog() {
            return new EventLog();
        }
    }

    static class EventLog {
        private final List<Object> events = new CopyOnWriteArrayList<>();

        void clear() {
            events.clear();
        }

        List<Object> snapshot() {
            return new ArrayList<>(events);
        }

        @EventListener
        void onCreated(ProjectCreatedEvent e) {
            events.add(e);
        }

        @EventListener
        void onSubmitted(ApplicationSubmittedEvent e) {
            events.add(e);
        }

        @EventListener
        void onAccepted(ApplicationAcceptedEvent e) {
            events.add(e);
        }
    }
}
