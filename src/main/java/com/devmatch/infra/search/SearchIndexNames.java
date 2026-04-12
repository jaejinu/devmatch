package com.devmatch.infra.search;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Externalized index-name holder consumed by {@code @Document(indexName = "#{...}")}
 * SpEL expressions. Centralising lets us change names via {@code app.search.index.*}
 * without touching annotations.
 */
@Getter
@Component("searchIndexNames")
public class SearchIndexNames {

    private final String projects;
    private final String techStacks;

    public SearchIndexNames(
        @Value("${app.search.index.projects:projects}") String projects,
        @Value("${app.search.index.tech-stacks:tech_stacks}") String techStacks
    ) {
        this.projects = projects;
        this.techStacks = techStacks;
    }

    public String projects() {
        return projects;
    }

    public String techStacks() {
        return techStacks;
    }
}
