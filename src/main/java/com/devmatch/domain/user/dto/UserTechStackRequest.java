package com.devmatch.domain.user.dto;

import com.devmatch.domain.user.Proficiency;
import jakarta.validation.constraints.NotNull;

public record UserTechStackRequest(
    @NotNull Long techStackId,
    @NotNull Proficiency proficiency
) {
}
