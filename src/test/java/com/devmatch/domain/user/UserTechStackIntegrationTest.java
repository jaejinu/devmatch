package com.devmatch.domain.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Real Postgres + Redis 상에서 {@code upsertFromGithubLanguages} 의 E2E 동작을 검증.
 * Flyway V2 seed 로 Java/Kotlin 등이 이미 있을 때 UserTechStack 매핑이 정확히 생성되는지 확인.
 */
@Testcontainers
@SpringBootTest(properties = {
    "spring.profiles.active=test",
    "spring.autoconfigure.exclude=" +
        "org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchClientAutoConfiguration," +
        "org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchRestClientAutoConfiguration," +
        "org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchDataAutoConfiguration," +
        "org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchRepositoriesAutoConfiguration"
})
class UserTechStackIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("devmatch")
        .withUsername("devmatch")
        .withPassword("devmatch");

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
    @Autowired UserTechStackRepository userTechStackRepository;
    @Autowired UserTechStackService userTechStackService;

    @Test
    @Transactional
    void upsertFromGithubLanguages_createsUserTechStackFromSeedLanguages() {
        User u = User.createFromGithub("gh-999", "octo-" + System.nanoTime(),
            "octo" + System.nanoTime() + "@example.com", null);
        u = userRepository.save(u);

        int added = userTechStackService.upsertFromGithubLanguages(u, Map.of(
            "Java", 5000L,
            "Kotlin", 2000L,
            "Rust", 800L // seed 에 없어 upsertByName 이 신규 생성
        ));

        assertThat(added).isEqualTo(3);
        var stacks = userTechStackRepository.findAllByUserId(u.getId());
        assertThat(stacks).hasSize(3);
        assertThat(stacks).allSatisfy(uts ->
            assertThat(uts.getProficiency()).isEqualTo(Proficiency.INTERMEDIATE));
        assertThat(stacks.stream().map(uts -> uts.getTechStack().getName()))
            .containsExactlyInAnyOrder("Java", "Kotlin", "Rust");
    }

    @Test
    @Transactional
    void upsertFromGithubLanguages_skipsExistingMappings() {
        User u = User.createFromGithub("gh-998", "dup-" + System.nanoTime(),
            "dup" + System.nanoTime() + "@example.com", null);
        u = userRepository.save(u);

        userTechStackService.upsertFromGithubLanguages(u, Map.of("Java", 100L));
        int second = userTechStackService.upsertFromGithubLanguages(u, Map.of("Java", 200L, "Python", 50L));

        assertThat(second).isEqualTo(1);
        assertThat(userTechStackRepository.findAllByUserId(u.getId())).hasSize(2);
    }
}
