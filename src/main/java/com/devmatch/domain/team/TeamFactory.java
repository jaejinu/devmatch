package com.devmatch.domain.team;

import com.devmatch.domain.project.Project;

public final class TeamFactory {

    private TeamFactory() {
    }

    public static Team create(Project project) {
        return Team.create(project);
    }
}
