package com.devmatch.infra.github;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.infra.github.model.GithubRepoSummary;
import com.devmatch.infra.github.model.GithubUserEmail;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

/**
 * GitHub REST API 호출 래퍼.
 * - per-user OAuth2 access token (있는 경우) 우선 사용, 없으면 app token_env 또는 unauth 호출.
 * - 타임아웃: {@link GithubApiProperties#timeout()}.
 * - 429/403 (rate limit) 은 {@link ApiException}(INTERNAL_ERROR, "github rate limited") 로 변환.
 */
@Slf4j
@Component
public class GithubApiClient {

    private static final int DEFAULT_MAX_PAGES = 5;
    private static final int REPO_LANGUAGE_MAX = 20;

    private final GithubApiProperties props;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    @Nullable private final StringRedisTemplate redis;

    public GithubApiClient(GithubApiProperties props,
                           ObjectMapper objectMapper,
                           @Nullable StringRedisTemplate redis) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.redis = redis;
        this.restClient = buildClient(props);
    }

    private static RestClient buildClient(GithubApiProperties props) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        Duration t = props.timeout() == null ? Duration.ofSeconds(5) : props.timeout();
        rf.setConnectTimeout((int) t.toMillis());
        rf.setReadTimeout((int) t.toMillis());

        return RestClient.builder()
            .baseUrl(props.baseUrl())
            .requestFactory(rf)
            .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
            .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
            .build();
    }

    /**
     * 공개 레포 목록. fork 제외. {@code maxPages} 까지 페이지네이션.
     */
    public List<GithubRepoSummary> listRepos(String login, int maxPages) {
        if (login == null || login.isBlank()) {
            return List.of();
        }
        int pages = maxPages <= 0 ? DEFAULT_MAX_PAGES : maxPages;
        List<GithubRepoSummary> all = new ArrayList<>();
        for (int p = 1; p <= pages; p++) {
            String path = "/users/" + login + "/repos?per_page=100&sort=updated&page=" + p;
            List<GithubRepoSummary> page = get(path, new TypeReference<List<GithubRepoSummary>>() {}, null);
            if (page == null || page.isEmpty()) {
                break;
            }
            for (GithubRepoSummary r : page) {
                if (r.fork() == null || !r.fork()) {
                    all.add(r);
                }
            }
            if (page.size() < 100) {
                break;
            }
        }
        return all;
    }

    /**
     * 상위 {@link #REPO_LANGUAGE_MAX} 개 repo 의 언어 바이트 합산.
     */
    public Map<String, Long> fetchLanguages(String login) {
        List<GithubRepoSummary> repos = listRepos(login, DEFAULT_MAX_PAGES);
        Map<String, Long> merged = new HashMap<>();
        int processed = 0;
        for (GithubRepoSummary repo : repos) {
            if (processed >= REPO_LANGUAGE_MAX) {
                break;
            }
            String path = "/repos/" + login + "/" + repo.name() + "/languages";
            Map<String, Long> langs = get(path, new TypeReference<Map<String, Long>>() {}, null);
            if (langs != null) {
                langs.forEach((k, v) -> merged.merge(k, v, Long::sum));
            }
            processed++;
        }
        return merged;
    }

    /**
     * 최근 {@code since} 이후 해당 사용자(author) 의 커밋 수. GitHub Search API
     * {@code total_count} 반환.
     */
    public int countRecentCommits(String login, Instant since) {
        if (login == null || login.isBlank() || since == null) {
            return 0;
        }
        String dateStr = DateTimeFormatter.ISO_INSTANT.format(since);
        String q = "author:" + login + " author-date:>=" + dateStr;
        String encoded = java.net.URLEncoder.encode(q, java.nio.charset.StandardCharsets.UTF_8);
        String path = "/search/commits?q=" + encoded + "&per_page=1";

        Map<String, Object> resp = get(path, new TypeReference<Map<String, Object>>() {},
            Map.of(HttpHeaders.ACCEPT, "application/vnd.github.cloak-preview+json"));
        if (resp == null) {
            return 0;
        }
        Object total = resp.get("total_count");
        if (total instanceof Number n) {
            return n.intValue();
        }
        return 0;
    }

    /**
     * per-user OAuth2 access token 을 사용해 /user/emails 조회. token 이 없으면 empty.
     */
    public List<GithubUserEmail> fetchEmails(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return List.of();
        }
        Map<String, String> headers = Map.of(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        List<GithubUserEmail> out = get("/user/emails", new TypeReference<List<GithubUserEmail>>() {}, headers);
        return out == null ? List.of() : out;
    }

    // -----------------------------------------------------------------
    // internal
    // -----------------------------------------------------------------

    private <T> T get(String pathAndQuery, TypeReference<T> type, @Nullable Map<String, String> extraHeaders) {
        try {
            RestClient.RequestHeadersSpec<?> spec = restClient.get()
                .uri(pathAndQuery)
                .accept(MediaType.APPLICATION_JSON);

            // service-level token (optional)
            String serviceToken = props.tokenEnv();
            boolean authApplied = false;
            if (extraHeaders != null) {
                for (Map.Entry<String, String> h : extraHeaders.entrySet()) {
                    spec = spec.header(h.getKey(), h.getValue());
                    if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(h.getKey())) {
                        authApplied = true;
                    }
                }
            }
            if (!authApplied && serviceToken != null && !serviceToken.isBlank()) {
                spec = spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceToken);
            }

            String body = spec.retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, resp) -> {
                    int sc = resp.getStatusCode().value();
                    if (sc == 429 || sc == 403) {
                        recordRateLimit();
                        throw new ApiException(ErrorCode.INTERNAL_ERROR, "github rate limited");
                    }
                    if (sc == 404) {
                        // swallowed below via null body
                        throw new HttpClientErrorException(resp.getStatusCode());
                    }
                    throw new ApiException(ErrorCode.INTERNAL_ERROR,
                        "github api error: status=" + sc);
                })
                .onStatus(HttpStatusCode::is5xxServerError, (req, resp) -> {
                    throw new HttpServerErrorException(resp.getStatusCode());
                })
                .body(String.class);

            if (body == null || body.isEmpty()) {
                return null;
            }
            return objectMapper.readValue(body, objectMapper.getTypeFactory().constructType(type.getType()));
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.warn("github api call failed for uri={}: {}", pathAndQuery, e.getMessage());
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "github api failure");
        }
    }

    private void recordRateLimit() {
        if (redis == null) {
            return;
        }
        try {
            String bucket = Instant.now().toString().substring(0, 13).replace("-", "").replace("T", "");
            String key = "github:rate:" + bucket;
            redis.opsForValue().increment(key);
            redis.expire(key, Duration.ofHours(2));
        } catch (Exception ignore) {
            // best effort
        }
    }

    // Exposed for tests to force a different baseUrl if needed.
    String baseUrl() {
        return props.baseUrl();
    }

    @SuppressWarnings("unused")
    private static final Map<String, String> UNUSED = Collections.emptyMap();
}
