package com.devmatch.domain.user.dto;

import com.devmatch.domain.user.ExperienceLevel;
import com.devmatch.domain.user.Role;
import java.util.List;
import java.util.Set;

/**
 * 프로필 응답. 본인 조회(isSelf=true)일 때는 email 포함, 타인 조회일 때는 null.
 */
public record UserProfileResponse(
    Long userId,
    String nickname,
    String email,            // 타인 조회 시 null
    String avatarUrl,
    String githubUsername,
    String bio,
    String portfolio,
    ExperienceLevel experienceLevel,
    Set<Role> preferredRoles,
    List<UserTechStackResponse> techStacks
) {
}
