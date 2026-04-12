package com.devmatch.domain.project.event;

public record ApplicationAcceptedEvent(Long applicationId,
                                       Long projectId,
                                       Long teamId,
                                       Long applicantId) {
}
