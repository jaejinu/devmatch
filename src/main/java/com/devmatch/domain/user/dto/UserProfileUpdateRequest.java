package com.devmatch.domain.user.dto;

import com.devmatch.domain.user.ExperienceLevel;
import com.devmatch.domain.user.Role;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record UserProfileUpdateRequest(
    @Size(max = 50) String nickname,
    @Size(max = 1000) String bio,
    @Size(max = 255) String portfolio,
    ExperienceLevel experienceLevel,
    Set<Role> preferredRoles
) {
}
