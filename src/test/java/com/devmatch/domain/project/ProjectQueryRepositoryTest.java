package com.devmatch.domain.project;

import static org.assertj.core.api.Assertions.assertThat;

import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
@SpringBootTest(properties = {
    "spring.profiles.active=test",
    "spring.autoconfigure.exclude=" +
        "org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchClientAutoConfiguration," +
        "org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchRestClientAutoConfiguration," +
        "org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchDataAutoConfiguration," +
        "org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchRepositoriesAutoConfiguration"
})
class ProjectQueryRepositoryTest {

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
    @Autowired ProjectRepository projectRepository;
    @Autowired ProjectQueryRepository queryRepository;

    @Test
    @Transactional
    void search_filtersByStatusCategoryAndQuery() {
        String ts = String.valueOf(System.nanoTime());
        User host = userRepository.save(User.createFromGithub("gh-q-" + ts,
            "q-" + ts, "q-" + ts + "@ex.com", null));

        Project pWeb = Project.create(host, "Alpha WEB " + ts, "first",
            ProjectCategory.WEB, 4, null, Set.of(1L, 2L));
        Project pApp = Project.create(host, "Beta APP " + ts, "second",
            ProjectCategory.APP, 4, null, Set.of(3L));
        projectRepository.save(pWeb);
        projectRepository.save(pApp);

        Page<Project> webResults = queryRepository.search(
            ProjectStatus.RECRUITING, ProjectCategory.WEB, null, "Alpha",
            PageRequest.of(0, 20));

        assertThat(webResults.getContent()).anyMatch(p -> p.getId().equals(pWeb.getId()));
        assertThat(webResults.getContent()).noneMatch(p -> p.getId().equals(pApp.getId()));
    }

    @Test
    @Transactional
    void search_filtersByTechStackIds() {
        String ts = String.valueOf(System.nanoTime());
        User host = userRepository.save(User.createFromGithub("gh-q2-" + ts,
            "q2-" + ts, "q2-" + ts + "@ex.com", null));
        Project hasTech = projectRepository.save(Project.create(host,
            "HasTech " + ts, "x", ProjectCategory.WEB, 1, null, Set.of(42L, 43L)));
        Project noTech = projectRepository.save(Project.create(host,
            "NoTech " + ts, "x", ProjectCategory.WEB, 1, null, Set.of(99L)));

        Page<Project> results = queryRepository.search(
            null, null, Set.of(42L), null, PageRequest.of(0, 20));

        assertThat(results.getContent()).anyMatch(p -> p.getId().equals(hasTech.getId()));
        assertThat(results.getContent()).noneMatch(p -> p.getId().equals(noTech.getId()));
    }
}
