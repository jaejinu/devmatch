package com.devmatch.domain.project.event;

public record ApplicationSubmittedEvent(Long applicationId,
                                        Long projectId,
                                        Long applicantId,
                                        Long hostId) {
}
