package com.devmatch.domain.search.reindex;

import com.devmatch.domain.search.ProjectSearchService;
import com.devmatch.domain.search.TechStackAutocompleteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;

/**
 * Façade for admin-initiated bulk re-indexing. Thin wrapper so controllers and
 * scheduled jobs share one entry point.
 */
@Slf4j
@Service
@ConditionalOnBean(ProjectSearchService.class)
@RequiredArgsConstructor
public class SearchReindexService {

    private final ProjectSearchService projectSearchService;
    private final TechStackAutocompleteService techStackAutocompleteService;

    public int reindexAllProjects() {
        int count = projectSearchService.bulkReindex();
        log.info("Bulk re-indexed {} project(s)", count);
        return count;
    }

    public int reindexAllTechStacks() {
        int count = techStackAutocompleteService.bulkReindex();
        log.info("Bulk re-indexed {} tech stack(s)", count);
        return count;
    }
}
