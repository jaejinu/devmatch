package com.devmatch.infra.github;

import com.devmatch.infra.github.model.ActivitySnapshot;
import com.devmatch.infra.github.model.GithubRepoSummary;
import com.devmatch.infra.github.model.GithubUserEmail;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class GithubActivityServiceImpl implements GithubActivityService {

    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final String CACHE_PREFIX = "github:activity:";

    private final GithubApiClient client;
    private final ObjectMapper objectMapper;
    @Nullable private final StringRedisTemplate redis;

    public GithubActivityServiceImpl(GithubApiClient client,
                                     ObjectMapper objectMapper,
                                     @Nullable StringRedisTemplate redis) {
        this.client = client;
        this.objectMapper = objectMapper;
        this.redis = redis;
    }

    @Override
    public ActivitySnapshot snapshot(String githubUsername) {
        if (githubUsername == null || githubUsername.isBlank()) {
            return emptySnapshot();
        }
        String key = CACHE_PREFIX + githubUsername.toLowerCase();

        if (redis != null) {
            try {
                String cached = redis.opsForValue().get(key);
                if (cached != null) {
                    return objectMapper.readValue(cached, ActivitySnapshot.class);
                }
            } catch (Exception e) {
                log.warn("activity cache read failed for {}: {}", githubUsername, e.getMessage());
            }
        }

        List<GithubRepoSummary> repos = client.listRepos(githubUsername, 5);
        int repoCount = repos.size();
        int totalStars = repos.stream()
            .mapToInt(r -> r.stargazersCount() == null ? 0 : r.stargazersCount())
            .sum();

        Map<String, Long> langs = client.fetchLanguages(githubUsername);
        int commits = client.countRecentCommits(githubUsername,
            Instant.now().minus(180, ChronoUnit.DAYS));

        ActivitySnapshot snap = new ActivitySnapshot(commits, repoCount, totalStars, langs, Instant.now());

        if (redis != null) {
            try {
                redis.opsForValue().set(key, objectMapper.writeValueAsString(snap), CACHE_TTL);
            } catch (Exception e) {
                log.warn("activity cache write failed for {}: {}", githubUsername, e.getMessage());
            }
        }
        return snap;
    }

    @Override
    public Optional<String> fetchPrimaryEmail(Long userId, String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return Optional.empty();
        }
        try {
            List<GithubUserEmail> emails = client.fetchEmails(accessToken);
            return emails.stream()
                .filter(GithubUserEmail::primary)
                .filter(GithubUserEmail::verified)
                .map(GithubUserEmail::email)
                .filter(e -> e != null && !e.isBlank())
                .findFirst();
        } catch (Exception e) {
            log.warn("fetchPrimaryEmail failed for userId={}: {}", userId, e.getMessage());
            return Optional.empty();
        }
    }

    private ActivitySnapshot emptySnapshot() {
        return new ActivitySnapshot(0, 0, 0, Map.of(), Instant.now());
    }
}
