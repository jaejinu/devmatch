package com.devmatch.domain.team.dto;

import com.devmatch.domain.team.Team;
import java.util.List;

public record TeamResponse(
    Long id,
    Long projectId,
    List<TeamMemberResponse> members
) {

    public static TeamResponse of(Team t) {
        return new TeamResponse(
            t.getId(),
            t.getProject() == null ? null : t.getProject().getId(),
            t.getMembers().stream().map(TeamMemberResponse::of).toList()
        );
    }
}
