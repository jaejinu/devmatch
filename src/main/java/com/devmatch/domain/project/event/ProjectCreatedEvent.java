package com.devmatch.domain.project.event;

public record ProjectCreatedEvent(Long projectId, Long hostId) {
}
