package com.devmatch.infra.github;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devmatch.common.error.ApiException;
import com.devmatch.infra.github.model.GithubRepoSummary;
import com.devmatch.infra.github.model.GithubUserEmail;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GithubApiClientTest {

    private WireMockServer wm;
    private GithubApiClient client;

    @BeforeEach
    void setUp() {
        wm = new WireMockServer(options().dynamicPort());
        wm.start();
        com.github.tomakehurst.wiremock.client.WireMock.configureFor("localhost", wm.port());

        GithubApiProperties props = new GithubApiProperties(
            "http://localhost:" + wm.port(),
            null,
            Duration.ofSeconds(5)
        );
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        client = new GithubApiClient(props, mapper, null);
    }

    @AfterEach
    void tearDown() {
        wm.stop();
    }

    @Test
    void listRepos_paginatesUntilLessThanFull() {
        stubFor(get(urlPathEqualTo("/users/alice/repos"))
            .withQueryParam("page", equalTo("1"))
            .willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody(buildRepoArray(100))));
        stubFor(get(urlPathEqualTo("/users/alice/repos"))
            .withQueryParam("page", equalTo("2"))
            .willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody(buildRepoArray(5))));

        List<GithubRepoSummary> repos = client.listRepos("alice", 5);

        assertThat(repos).hasSize(105);
    }

    @Test
    void fetchLanguages_mergesAcrossRepos() {
        // repos API
        stubFor(get(urlPathEqualTo("/users/bob/repos"))
            .withQueryParam("page", equalTo("1"))
            .willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("""
                    [
                      {"name":"r1","language":"Java","stargazers_count":0,"pushed_at":"2025-01-01T00:00:00Z","fork":false},
                      {"name":"r2","language":"Kotlin","stargazers_count":1,"pushed_at":"2025-01-02T00:00:00Z","fork":false}
                    ]
                    """)));
        stubFor(get(urlPathEqualTo("/repos/bob/r1/languages"))
            .willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"Java\":1000,\"Python\":200}")));
        stubFor(get(urlPathEqualTo("/repos/bob/r2/languages"))
            .willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"Kotlin\":500,\"Java\":300}")));

        Map<String, Long> merged = client.fetchLanguages("bob");

        assertThat(merged.get("Java")).isEqualTo(1300L);
        assertThat(merged.get("Kotlin")).isEqualTo(500L);
        assertThat(merged.get("Python")).isEqualTo(200L);
    }

    @Test
    void countRecentCommits_readsTotalCount() {
        stubFor(get(urlPathEqualTo("/search/commits"))
            .willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"total_count\":42,\"items\":[]}")));

        int n = client.countRecentCommits("alice", Instant.now().minus(30, ChronoUnit.DAYS));
        assertThat(n).isEqualTo(42);
    }

    @Test
    void fetchEmails_sendsBearerAuth() {
        stubFor(get(urlEqualTo("/user/emails"))
            .willReturn(aResponse().withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("""
                    [
                      {"email":"hidden@example.com","primary":false,"verified":true,"visibility":"public"},
                      {"email":"real@example.com","primary":true,"verified":true,"visibility":"private"}
                    ]
                    """)));

        List<GithubUserEmail> out = client.fetchEmails("gho_test");

        assertThat(out).hasSize(2);
        assertThat(out.stream().filter(GithubUserEmail::primary).findFirst().orElseThrow().email())
            .isEqualTo("real@example.com");
        verify(getRequestedFor(urlEqualTo("/user/emails"))
            .withHeader("Authorization", equalTo("Bearer gho_test")));
    }

    @Test
    void rateLimit_429_translatesToApiException() {
        stubFor(get(urlPathEqualTo("/users/spammer/repos"))
            .willReturn(aResponse().withStatus(429)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"message\":\"API rate limit exceeded\"}")));

        assertThatThrownBy(() -> client.listRepos("spammer", 1))
            .isInstanceOf(ApiException.class)
            .hasMessageContaining("rate limited");
    }

    @Test
    void fetchEmails_withNullToken_returnsEmpty() {
        assertThat(client.fetchEmails(null)).isEmpty();
        assertThat(client.fetchEmails("")).isEmpty();
    }

    // -------- helpers --------
    private static String buildRepoArray(int size) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < size; i++) {
            if (i > 0) sb.append(",");
            sb.append("{\"name\":\"r").append(i).append("\",")
              .append("\"language\":\"Java\",")
              .append("\"stargazers_count\":0,")
              .append("\"pushed_at\":\"2025-01-01T00:00:00Z\",")
              .append("\"fork\":false}");
        }
        sb.append("]");
        return sb.toString();
    }
}
