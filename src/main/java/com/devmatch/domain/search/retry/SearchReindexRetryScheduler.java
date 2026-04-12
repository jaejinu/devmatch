package com.devmatch.domain.search.retry;

import com.devmatch.domain.search.ProjectSearchService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically drains the retry queue. Each id is re-indexed; failures bump the
 * per-id attempt counter. When attempts exceed {@code maxAttempts} the id is
 * discarded (counter cleared) so it does not loop forever.
 */
@Slf4j
@Component
@ConditionalOnBean(ProjectSearchService.class)
@RequiredArgsConstructor
public class SearchReindexRetryScheduler {

    /** Upper bound on how many ids we drain per tick to avoid starving other jobs. */
    private static final int TICK_BATCH_SIZE = 100;

    private final SearchReindexRetryQueue queue;
    private final ProjectSearchService projectSearchService;

    @Value("${app.search.reindex-retry.max-attempts:3}")
    private int maxAttempts;

    @Scheduled(fixedDelayString = "${app.search.reindex-retry.poll-interval-ms:300000}",
        initialDelayString = "${app.search.reindex-retry.initial-delay-ms:60000}")
    public void drain() {
        List<Long> batch = queue.poll(TICK_BATCH_SIZE);
        if (batch.isEmpty()) {
            return;
        }
        log.info("search-reindex-retry: draining {} id(s)", batch.size());
        for (Long projectId : batch) {
            processOne(projectId);
        }
    }

    /** Exposed for tests — process a single id with retry accounting. */
    public void processOne(Long projectId) {
        long attempts = queue.incrementAttempts(projectId);
        try {
            projectSearchService.index(projectId);
            queue.clearAttempts(projectId);
            log.debug("search-reindex-retry: succeeded id={} attempt={}", projectId, attempts);
        } catch (Exception e) {
            if (attempts >= maxAttempts) {
                log.warn("search-reindex-retry: giving up id={} after {} attempts: {}",
                    projectId, attempts, e.getMessage());
                queue.clearAttempts(projectId);
            } else {
                log.warn("search-reindex-retry: failed id={} attempt={} -> re-queue: {}",
                    projectId, attempts, e.getMessage());
                queue.enqueue(projectId);
            }
        }
    }
}
