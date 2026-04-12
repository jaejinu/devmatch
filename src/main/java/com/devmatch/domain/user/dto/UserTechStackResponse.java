package com.devmatch.domain.user.dto;

import com.devmatch.domain.user.Proficiency;
import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.UserTechStack;

public record UserTechStackResponse(
    Long techStackId,
    String name,
    TechCategory category,
    Proficiency proficiency
) {

    public static UserTechStackResponse of(UserTechStack uts) {
        var ts = uts.getTechStack();
        return new UserTechStackResponse(
            ts.getId(),
            ts.getName(),
            ts.getCategory(),
            uts.getProficiency()
        );
    }
}
