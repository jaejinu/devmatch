package com.devmatch.common;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Boots the full Spring application context against a Postgres Testcontainer,
 * forcing Flyway to migrate V1 and then Hibernate to validate the schema against
 * every JPA entity.
 *
 * Redis / Elasticsearch autoconfiguration is disabled here so P0 can prove the
 * core persistence wiring works without requiring those containers as well.
 * Later phases (P2 search, P6 chat cache) will replace this with richer tests.
 */
@Testcontainers
@SpringBootTest(properties = {
    "spring.profiles.active=test",
    "spring.autoconfigure.exclude=" +
        "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration," +
        "org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration," +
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

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");

        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");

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
    }
}
