package com.devmatch.domain.search;

import com.devmatch.domain.project.event.ProjectCreatedEvent;
import com.devmatch.domain.project.event.ProjectRecruitingClosedEvent;
import com.devmatch.domain.search.retry.SearchReindexRetryQueue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Reacts to project lifecycle events by indexing the affected project into ES.
 * Listens {@code AFTER_COMMIT} to avoid indexing half-persisted state; if indexing
 * itself throws (ES down, transient error) we push the id onto the Redis retry
 * queue so {@link SearchReindexRetryScheduler} can pick it up later.
 */
@Slf4j
@Component
@ConditionalOnBean(ProjectSearchService.class)
@RequiredArgsConstructor
public class ProjectIndexEventListener {

    private final ProjectSearchService projectSearchService;
    private final SearchReindexRetryQueue retryQueue;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onProjectCreated(ProjectCreatedEvent event) {
        indexSafely(event.projectId(), "ProjectCreated");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRecruitingClosed(ProjectRecruitingClosedEvent event) {
        indexSafely(event.projectId(), "ProjectRecruitingClosed");
    }

    private void indexSafely(Long projectId, String source) {
        if (projectId == null) {
            return;
        }
        try {
            projectSearchService.index(projectId);
            log.debug("[{}] indexed project id={}", source, projectId);
        } catch (Exception e) {
            log.warn("[{}] index failed id={} -> enqueue retry: {}", source, projectId, e.getMessage());
            retryQueue.enqueue(projectId);
        }
    }
}
