package com.devmatch.domain.project.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ApplicationSubmitRequest(
    @NotNull Long roleId,
    @Size(max = 1000) String message
) {
}
