package com.devmatch.domain.matching;

import com.devmatch.domain.project.event.ProjectCreatedEvent;
import com.devmatch.domain.project.event.ProjectRecruitingClosedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Recomputes match scores once the originating transaction for a project lifecycle
 * event has actually committed. Using {@code AFTER_COMMIT} avoids racing on
 * half-persisted project data.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MatchingEventListener {

    private final MatchingService matchingService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onProjectCreated(ProjectCreatedEvent event) {
        log.debug("onProjectCreated -> recomputeForProject projectId={}", event.projectId());
        try {
            matchingService.recomputeForProject(event.projectId());
        } catch (Exception e) {
            log.warn("recompute after ProjectCreated failed projectId={}: {}",
                event.projectId(), e.getMessage());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRecruitingClosed(ProjectRecruitingClosedEvent event) {
        log.debug("onRecruitingClosed -> recomputeForProject projectId={}", event.projectId());
        try {
            matchingService.recomputeForProject(event.projectId());
        } catch (Exception e) {
            log.warn("recompute after RecruitingClosed failed projectId={}: {}",
                event.projectId(), e.getMessage());
        }
    }
}
