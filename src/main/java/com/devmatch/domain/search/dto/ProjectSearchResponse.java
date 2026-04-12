package com.devmatch.domain.search.dto;

import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectStatus;
import com.devmatch.domain.search.ProjectDocument;
import java.util.List;

/**
 * Search result DTO. When a highlight exists for a field, the {@code highlighted*}
 * variant is populated with {@code <em>} tags; otherwise the plain text is echoed.
 */
public record ProjectSearchResponse(
    Long id,
    Long hostId,
    String title,
    String highlightedTitle,
    String description,
    String highlightedDescription,
    ProjectStatus status,
    ProjectCategory category,
    List<Long> techStackIds,
    List<String> techStackNames,
    Float score
) {

    public static ProjectSearchResponse of(ProjectDocument doc,
                                           String highlightedTitle,
                                           String highlightedDescription,
                                           Float score) {
        return new ProjectSearchResponse(
            doc.getId(),
            doc.getHostId(),
            doc.getTitle(),
            highlightedTitle == null ? doc.getTitle() : highlightedTitle,
            doc.getDescription(),
            highlightedDescription == null ? doc.getDescription() : highlightedDescription,
            doc.getStatus(),
            doc.getCategory(),
            doc.getTechStackIds() == null ? List.of() : doc.getTechStackIds(),
            doc.getTechStackNames() == null ? List.of() : doc.getTechStackNames(),
            score
        );
    }
}
