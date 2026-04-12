package com.devmatch.infra.github.model;

/**
 * GitHub {@code /repos/{owner}/{repo}/languages} 응답의 한 엔트리를 단순화한 구조체.
 * API 원본은 {@code Map<String, Long>} JSON 이지만, 호출부에 따라 record 형태가 필요할 때 사용한다.
 */
public record LanguageBytes(String language, long bytes) {
}
