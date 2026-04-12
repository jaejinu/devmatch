package com.devmatch.domain.search.dto;

import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectStatus;
import java.util.List;

/**
 * Search query DTO — {@code q} is the full-text term, remaining fields are strict filters.
 * All fields are optional.
 */
public record ProjectSearchRequest(
    String q,
    ProjectStatus status,
    ProjectCategory category,
    List<Long> techStackIds
) {

    public static ProjectSearchRequest of(String q,
                                          ProjectStatus status,
                                          ProjectCategory category,
                                          List<Long> techStackIds) {
        return new ProjectSearchRequest(q, status, category, techStackIds);
    }

    public boolean hasQuery() {
        return q != null && !q.isBlank();
    }
}
