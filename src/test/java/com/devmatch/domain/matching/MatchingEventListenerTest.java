package com.devmatch.domain.matching;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.devmatch.domain.project.event.ProjectCreatedEvent;
import com.devmatch.domain.project.event.ProjectRecruitingClosedEvent;
import org.junit.jupiter.api.Test;

class MatchingEventListenerTest {

    private final MatchingService matchingService = mock(MatchingService.class);
    private final MatchingEventListener listener = new MatchingEventListener(matchingService);

    @Test
    void onProjectCreated_triggersRecomputeForProject() {
        listener.onProjectCreated(new ProjectCreatedEvent(42L, 1L));
        verify(matchingService, times(1)).recomputeForProject(42L);
    }

    @Test
    void onRecruitingClosed_triggersRecomputeForProject() {
        listener.onRecruitingClosed(new ProjectRecruitingClosedEvent(99L));
        verify(matchingService, times(1)).recomputeForProject(99L);
    }
}
