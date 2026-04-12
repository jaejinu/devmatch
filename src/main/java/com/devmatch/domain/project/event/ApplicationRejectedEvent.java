package com.devmatch.domain.project.event;

public record ApplicationRejectedEvent(Long applicationId,
                                       Long projectId,
                                       Long applicantId) {
}
