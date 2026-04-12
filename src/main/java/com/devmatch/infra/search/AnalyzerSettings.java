package com.devmatch.infra.search;

/**
 * Declarative marker holding the ES analyzer tuning contract for this project.
 * The actual settings live in {@code resources/elasticsearch/analyzer-settings.json}
 * and are applied via {@code @Setting(settingPath = ...)} on each @Document class.
 *
 * <p>Analyzer pipeline: {@code standard tokenizer → lowercase → cjk_bigram → edge_ngram(1,20)}.
 * Rationale:
 * <ul>
 *   <li>{@code cjk_bigram} gives us reasonable Korean/Chinese/Japanese matching without pulling a
 *       heavy dictionary-based analyzer like Nori (would require plugin install).</li>
 *   <li>{@code edge_ngram(1,20)} on the index side means user typing "sp" matches "Spring Boot"
 *       at query-time with the same analyzer — no prefix-query gymnastics needed.</li>
 * </ul>
 */
public final class AnalyzerSettings {

    public static final String ANALYZER_NAME = "ngram_korean";
    public static final int EDGE_NGRAM_MIN = 1;
    public static final int EDGE_NGRAM_MAX = 20;

    private AnalyzerSettings() {
    }
}
