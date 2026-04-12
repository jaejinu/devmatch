package com.devmatch.domain.user.dto;

import com.devmatch.domain.user.ExperienceLevel;
import com.devmatch.domain.user.User;

/**
 * 목록/카드용 경량 응답. 민감 정보(email, githubId) 미노출.
 */
public record UserSummaryResponse(
    Long userId,
    String nickname,
    String avatarUrl,
    ExperienceLevel experienceLevel
) {

    public static UserSummaryResponse of(User user) {
        return new UserSummaryResponse(
            user.getId(),
            user.getNickname(),
            user.getAvatarUrl(),
            user.getExperienceLevel()
        );
    }
}
