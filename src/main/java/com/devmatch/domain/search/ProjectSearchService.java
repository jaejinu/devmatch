package com.devmatch.domain.search;

import com.devmatch.domain.search.dto.ProjectSearchRequest;
import com.devmatch.domain.search.dto.ProjectSearchResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Elasticsearch-backed project search + indexing facade. Implementations must
 * be safe to call from {@code @TransactionalEventListener(AFTER_COMMIT)} hooks
 * because the publishing transaction is already committed.
 */
public interface ProjectSearchService {

    Page<ProjectSearchResponse> search(ProjectSearchRequest req, Pageable pageable);

    /** Load from DB and upsert into ES. Missing project id is treated as a delete. */
    void index(Long projectId);

    /** Rebuild the full projects index from DB (all statuses). */
    int bulkReindex();

    void delete(Long projectId);
}
