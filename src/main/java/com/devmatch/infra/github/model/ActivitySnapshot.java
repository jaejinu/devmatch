package com.devmatch.infra.github.model;

import java.time.Instant;
import java.util.Map;

public record ActivitySnapshot(
    int commitsLast6Months,
    int repoCount,
    int totalStars,
    Map<String, Long> languageBytes,
    Instant fetchedAt
) {
}
