package com.devmatch.domain.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record ChatFileUploadRequest(
    @NotBlank String filename,
    @NotBlank String contentType,
    @Positive long sizeBytes
) {
}
