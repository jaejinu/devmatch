package com.devmatch.domain.search;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.devmatch.domain.project.event.ProjectCreatedEvent;
import com.devmatch.domain.project.event.ProjectRecruitingClosedEvent;
import com.devmatch.domain.search.retry.SearchReindexRetryQueue;
import org.junit.jupiter.api.Test;

class ProjectIndexEventListenerTest {

    private final ProjectSearchService searchService = mock(ProjectSearchService.class);
    private final SearchReindexRetryQueue queue = mock(SearchReindexRetryQueue.class);
    private final ProjectIndexEventListener listener = new ProjectIndexEventListener(searchService, queue);

    @Test
    void onProjectCreated_successfulIndex_noRetryEnqueued() {
        listener.onProjectCreated(new ProjectCreatedEvent(42L, 1L));
        verify(searchService, times(1)).index(42L);
        verify(queue, never()).enqueue(42L);
    }

    @Test
    void onProjectCreated_indexThrows_enqueuesRetry() {
        doThrow(new RuntimeException("ES down")).when(searchService).index(42L);
        listener.onProjectCreated(new ProjectCreatedEvent(42L, 1L));
        verify(queue, times(1)).enqueue(42L);
    }

    @Test
    void onRecruitingClosed_successfulIndex() {
        listener.onRecruitingClosed(new ProjectRecruitingClosedEvent(99L));
        verify(searchService, times(1)).index(99L);
        verify(queue, never()).enqueue(99L);
    }

    @Test
    void onRecruitingClosed_indexThrows_enqueuesRetry() {
        doThrow(new RuntimeException("boom")).when(searchService).index(99L);
        listener.onRecruitingClosed(new ProjectRecruitingClosedEvent(99L));
        verify(queue, times(1)).enqueue(99L);
    }

    @Test
    void nullProjectId_shortCircuits() {
        listener.onProjectCreated(new ProjectCreatedEvent(null, null));
        verify(searchService, never()).index(org.mockito.ArgumentMatchers.any());
        verify(queue, never()).enqueue(org.mockito.ArgumentMatchers.any());
    }
}
