package com.devmatch.domain.team.dto;

import com.devmatch.domain.team.TeamMember;
import com.devmatch.domain.user.Role;

public record TeamMemberResponse(
    Long id,
    Long userId,
    String nickname,
    Role role
) {

    public static TeamMemberResponse of(TeamMember m) {
        return new TeamMemberResponse(
            m.getId(),
            m.getUser() == null ? null : m.getUser().getId(),
            m.getUser() == null ? null : m.getUser().getNickname(),
            m.getRole()
        );
    }
}
