package com.devmatch.infra.github;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.github")
public record GithubApiProperties(
    String baseUrl,
    String tokenEnv,
    Duration timeout
) {

    public GithubApiProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://api.github.com";
        }
        if (timeout == null) {
            timeout = Duration.ofSeconds(5);
        }
    }
}
