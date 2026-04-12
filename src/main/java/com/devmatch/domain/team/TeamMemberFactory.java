package com.devmatch.domain.team;

import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.User;

public final class TeamMemberFactory {

    private TeamMemberFactory() {
    }

    public static TeamMember create(Team team, User user, Role role) {
        return TeamMember.create(team, user, role);
    }
}
