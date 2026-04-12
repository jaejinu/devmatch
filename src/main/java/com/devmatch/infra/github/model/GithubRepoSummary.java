package com.devmatch.infra.github.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;

/**
 * {@code GET /users/{login}/repos} 응답 중 필요한 필드만 추출.
 * 알 수 없는 필드는 무시한다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GithubRepoSummary(
    String name,
    String language,
    @JsonProperty("stargazers_count") Integer stargazersCount,
    @JsonProperty("pushed_at") Instant pushedAt,
    @JsonProperty("fork") Boolean fork
) {
}
