package com.devmatch.domain.matching;

import com.devmatch.domain.project.MatchingTrigger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Bridges the P3-owned {@link MatchingTrigger} interface to this phase's
 * {@link MatchingService}. Its presence as a {@code @Component} makes
 * {@code Optional<MatchingTrigger>} in {@code ProjectService} resolve to
 * a real implementation at boot.
 *
 * <p>Synchronous today — a future enhancement may wrap the delegate in
 * {@code @Async}. Left as a TODO since enabling async requires
 * {@code @EnableAsync} and a scoped executor.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MatchingTriggerImpl implements MatchingTrigger {

    private final MatchingService matchingService;

    @Override
    public void recomputeForProject(Long projectId) {
        if (projectId == null) {
            return;
        }
        // TODO: consider @Async with dedicated executor to decouple request thread.
        log.debug("MatchingTriggerImpl#recomputeForProject projectId={}", projectId);
        matchingService.recomputeForProject(projectId);
    }
}
