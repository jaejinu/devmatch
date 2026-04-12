package com.devmatch.infra.github.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GithubUserEmail(
    String email,
    boolean primary,
    boolean verified,
    String visibility
) {
}
