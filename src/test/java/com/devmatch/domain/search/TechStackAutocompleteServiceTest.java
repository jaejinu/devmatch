package com.devmatch.domain.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.devmatch.domain.search.dto.TechStackAutocompleteResponse;
import com.devmatch.domain.techstack.TechStackService;
import com.devmatch.domain.user.TechCategory;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = {"spring.profiles.active=test"})
class TechStackAutocompleteServiceTest {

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

    @Autowired TechStackService techStackService;
    @Autowired TechStackAutocompleteService autocompleteService;
    @Autowired ElasticsearchOperations elasticsearchOperations;

    @BeforeEach
    void resetIndex() {
        IndexOperations ops = elasticsearchOperations.indexOps(TechStackDocument.class);
        if (ops.exists()) {
            ops.delete();
        }
        ops.createWithMapping();
    }

    @Test
    @Transactional
    void autocomplete_prefix_sp_returnsSpringAndSpringBoot() {
        String suffix = String.valueOf(System.nanoTime());
        techStackService.create("Spring-" + suffix, TechCategory.FRAMEWORK, null);
        techStackService.create("Spring Boot-" + suffix, TechCategory.FRAMEWORK, null);
        techStackService.create("React-" + suffix, TechCategory.FRAMEWORK, null);

        int indexed = autocompleteService.bulkReindex();
        assertThat(indexed).isGreaterThanOrEqualTo(3);

        await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(300)).untilAsserted(() -> {
            List<TechStackAutocompleteResponse> results = autocompleteService.autocomplete("sp", 10);
            assertThat(results).extracting(TechStackAutocompleteResponse::name)
                .anyMatch(n -> n.toLowerCase().startsWith("spring"));
            assertThat(results).noneMatch(r -> r.name().toLowerCase().startsWith("react"));
        });
    }

    @Test
    @Transactional
    void autocomplete_emptyPrefix_returnsEmptyList() {
        assertThat(autocompleteService.autocomplete("", 10)).isEmpty();
        assertThat(autocompleteService.autocomplete("   ", 10)).isEmpty();
        assertThat(autocompleteService.autocomplete(null, 10)).isEmpty();
    }
}
