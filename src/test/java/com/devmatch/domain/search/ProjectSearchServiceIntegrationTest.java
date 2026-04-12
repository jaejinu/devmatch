package com.devmatch.domain.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectRepository;
import com.devmatch.domain.project.ProjectStatus;
import com.devmatch.domain.search.dto.ProjectSearchRequest;
import com.devmatch.domain.search.dto.ProjectSearchResponse;
import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import com.devmatch.domain.techstack.TechStackService;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = {
    "spring.profiles.active=test"
})
class ProjectSearchServiceIntegrationTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES =
        new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("devmatch").withUsername("devmatch").withPassword("devmatch");

    @SuppressWarnings("resource")
    static final GenericContainer<?> REDIS =
        new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    @SuppressWarnings("resource")
    static final ElasticsearchContainer ELASTICSEARCH =
        new ElasticsearchContainer(DockerImageName
            .parse("docker.elastic.co/elasticsearch/elasticsearch:8.14.3"))
            .withEnv("xpack.security.enabled", "false")
            .withEnv("discovery.type", "single-node")
            .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m")
            .withStartupTimeout(Duration.ofMinutes(3));

    static {
        POSTGRES.start();
        REDIS.start();
        ELASTICSEARCH.start();
    }

    @DynamicPropertySource
    static void register(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        r.add("spring.flyway.enabled", () -> "true");
        r.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        r.add("spring.data.redis.host", REDIS::getHost);
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        r.add("spring.elasticsearch.uris", () -> "http://" + ELASTICSEARCH.getHttpHostAddress());
        r.add("app.jwt.secret", () -> "test-secret-value-that-is-long-enough-32-chars!!");
        r.add("spring.security.oauth2.client.registration.github.client-id", () -> "test-client-id");
        r.add("spring.security.oauth2.client.registration.github.client-secret", () -> "test-client-secret");
    }

    @Autowired UserRepository userRepository;
    @Autowired ProjectRepository projectRepository;
    @Autowired TechStackService techStackService;
    @Autowired ProjectSearchService projectSearchService;
    @Autowired ElasticsearchOperations elasticsearchOperations;

    private Long stackSpringId;
    private Long stackReactId;

    @BeforeEach
    void prepareIndex() {
        IndexOperations ops = elasticsearchOperations.indexOps(ProjectDocument.class);
        if (ops.exists()) {
            ops.delete();
        }
        ops.createWithMapping();
    }

    @Test
    @Transactional
    void search_fullTextHighlightAndFilters() {
        String ts = String.valueOf(System.nanoTime());
        User host = userRepository.save(User.createFromGithub("gh-" + ts,
            "u-" + ts, "u-" + ts + "@ex.com", null));

        TechStack spring = techStackService.create("Spring-" + ts, TechCategory.FRAMEWORK, null);
        TechStack react = techStackService.create("React-" + ts, TechCategory.FRAMEWORK, null);
        stackSpringId = spring.getId();
        stackReactId = react.getId();

        Project shop = projectRepository.save(Project.create(host,
            "Online Shop " + ts, "ecommerce shopping mall with spring",
            ProjectCategory.WEB, 4, null, Set.of(stackSpringId)));
        Project chat = projectRepository.save(Project.create(host,
            "Chat App " + ts, "react realtime chat messaging",
            ProjectCategory.WEB, 4, null, Set.of(stackReactId)));
        Project analytics = projectRepository.save(Project.create(host,
            "Analytics " + ts, "data analytics dashboard",
            ProjectCategory.AI, 4, null, Set.of(stackSpringId, stackReactId)));

        projectSearchService.index(shop.getId());
        projectSearchService.index(chat.getId());
        projectSearchService.index(analytics.getId());

        // The index refresh interval is 1s — use awaitility to avoid flakes.
        await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(300)).untilAsserted(() -> {
            Page<ProjectSearchResponse> r = projectSearchService.search(
                ProjectSearchRequest.of("shop", null, null, null),
                PageRequest.of(0, 10));
            assertThat(r.getTotalElements()).isGreaterThanOrEqualTo(1);
            assertThat(r.getContent()).anyMatch(x -> x.id().equals(shop.getId()));
        });

        // Highlight: the title "Online Shop ..." should surface with <em>shop</em> (lowercase because analyzer normalizes).
        Page<ProjectSearchResponse> hits = projectSearchService.search(
            ProjectSearchRequest.of("shop", null, null, null),
            PageRequest.of(0, 10));
        ProjectSearchResponse shopHit = hits.getContent().stream()
            .filter(x -> x.id().equals(shop.getId()))
            .findFirst()
            .orElseThrow();
        assertThat(shopHit.highlightedTitle().toLowerCase()).contains("<em>");

        // Stack filter: only analytics and shop include spring; chat must not.
        Page<ProjectSearchResponse> byStack = projectSearchService.search(
            ProjectSearchRequest.of(null, null, null, List.of(stackSpringId)),
            PageRequest.of(0, 10));
        assertThat(byStack.getContent()).anyMatch(x -> x.id().equals(shop.getId()));
        assertThat(byStack.getContent()).noneMatch(x -> x.id().equals(chat.getId()));
    }

    @Test
    @Transactional
    void bulkReindex_indexesAllProjects() {
        String ts = String.valueOf(System.nanoTime());
        User host = userRepository.save(User.createFromGithub("gh-b-" + ts,
            "b-" + ts, "b-" + ts + "@ex.com", null));
        projectRepository.save(Project.create(host, "Bulk Alpha " + ts, "first bulk",
            ProjectCategory.WEB, 1, null, Set.of()));
        projectRepository.save(Project.create(host, "Bulk Beta " + ts, "second bulk",
            ProjectCategory.APP, 1, null, Set.of()));

        int indexed = projectSearchService.bulkReindex();
        assertThat(indexed).isGreaterThanOrEqualTo(2);

        await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(300)).untilAsserted(() -> {
            Page<ProjectSearchResponse> r = projectSearchService.search(
                ProjectSearchRequest.of("bulk", null, null, null),
                PageRequest.of(0, 20));
            assertThat(r.getTotalElements()).isGreaterThanOrEqualTo(2);
        });
    }

    @Test
    @Transactional
    void statusFilter_excludesNonMatching() {
        String ts = String.valueOf(System.nanoTime());
        User host = userRepository.save(User.createFromGithub("gh-s-" + ts,
            "s-" + ts, "s-" + ts + "@ex.com", null));
        Project recruiting = projectRepository.save(Project.create(host,
            "Recruiter " + ts, "recruiting now",
            ProjectCategory.WEB, 1, null, Set.of()));
        Project closed = projectRepository.save(Project.create(host,
            "Closed " + ts, "already shut",
            ProjectCategory.WEB, 1, null, Set.of()));
        closed.closeRecruiting();
        projectRepository.save(closed);

        projectSearchService.index(recruiting.getId());
        projectSearchService.index(closed.getId());

        await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(300)).untilAsserted(() -> {
            Page<ProjectSearchResponse> r = projectSearchService.search(
                ProjectSearchRequest.of(null, ProjectStatus.CLOSED, null, null),
                PageRequest.of(0, 10));
            assertThat(r.getContent()).anyMatch(x -> x.id().equals(closed.getId()));
            assertThat(r.getContent()).noneMatch(x -> x.id().equals(recruiting.getId()));
        });
    }
}
