package com.devmatch.domain.techstack;

import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class TechStackDto {

    private TechStackDto() {
    }

    public record Response(Long id, String name, TechCategory category, String iconUrl) {
        public static Response of(TechStack ts) {
            return new Response(ts.getId(), ts.getName(), ts.getCategory(), ts.getIconUrl());
        }
    }

    public record CreateRequest(
        @NotBlank String name,
        @NotNull TechCategory category,
        String iconUrl
    ) {
    }
}
