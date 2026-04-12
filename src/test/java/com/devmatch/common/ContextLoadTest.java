package com.devmatch.common;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Boots the full Spring application context against Postgres + Redis Testcontainers,
 * forcing Flyway to migrate V1 and then Hibernate to validate the schema against
 * every JPA entity.
 *
 * Elasticsearch autoconfiguration is still disabled here (P2 search phase re-enables it).
 * Redis is required starting from P1 since JwtService depends on StringRedisTemplate.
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
class ContextLoadTest {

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

        // Minimal secret so configuration binding succeeds.
        registry.add("app.jwt.secret", () -> "test-secret-value-that-is-long-enough-32-chars!!");

        // OAuth2 GitHub client id/secret are validated at context start; provide
        // dummy values so security autoconfiguration can boot.
        registry.add("spring.security.oauth2.client.registration.github.client-id", () -> "test-client-id");
        registry.add("spring.security.oauth2.client.registration.github.client-secret", () -> "test-client-secret");
    }

    @Test
    void contextLoads() {
        // Successful context load implies:
        //  - Flyway V1__init.sql applied without error
        //  - Hibernate ddl-auto=validate passed against every @Entity
        //  - Security / OAuth2 / JWT wiring boots
    }
}
