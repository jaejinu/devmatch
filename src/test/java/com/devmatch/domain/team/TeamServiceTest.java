package com.devmatch.domain.team;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.User;
import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TeamServiceTest {

    private final TeamRepository teamRepository = mock(TeamRepository.class);
    private final TeamMemberRepository teamMemberRepository = mock(TeamMemberRepository.class);
    private final ChatRoomProvisioner chatProv = mock(ChatRoomProvisioner.class);

    private static void setId(Object e, Long id) {
        try {
            Field f = e.getClass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(e, id);
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private Project project() {
        User host = User.createFromGithub("gh-1", "host", "host@ex.com", null);
        setId(host, 1L);
        Project p = Project.create(host, "t", null, ProjectCategory.WEB, 1, null, null);
        setId(p, 10L);
        return p;
    }

    private User applicant() {
        User u = User.createFromGithub("gh-2", "app", "app@ex.com", null);
        setId(u, 2L);
        return u;
    }

    @Test
    void ensureTeamAndAdd_createsTeamIfAbsent_andAddsMember() {
        TeamService service = new TeamService(teamRepository, teamMemberRepository, Optional.empty());

        Project p = project();
        User u = applicant();
        when(teamRepository.findByProject_Id(10L)).thenReturn(Optional.empty());
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team t = inv.getArgument(0);
            setId(t, 888L);
            return t;
        });
        when(teamMemberRepository.existsByTeam_IdAndUser_Id(888L, 2L)).thenReturn(false);

        Team team = service.ensureTeamAndAdd(p, u, Role.BACKEND);

        assertThat(team.getId()).isEqualTo(888L);
        verify(teamRepository, times(1)).save(any(Team.class));
        verify(teamMemberRepository, times(1)).save(any(TeamMember.class));
    }

    @Test
    void ensureTeamAndAdd_reusesExistingTeamAndSkipsDuplicateMember() {
        TeamService service = new TeamService(teamRepository, teamMemberRepository, Optional.empty());

        Project p = project();
        User u = applicant();
        Team existing = Team.create(p);
        setId(existing, 888L);

        when(teamRepository.findByProject_Id(10L)).thenReturn(Optional.of(existing));
        when(teamMemberRepository.existsByTeam_IdAndUser_Id(888L, 2L)).thenReturn(true);

        Team team = service.ensureTeamAndAdd(p, u, Role.BACKEND);

        assertThat(team).isSameAs(existing);
        verify(teamRepository, never()).save(any(Team.class));
        verify(teamMemberRepository, never()).save(any(TeamMember.class));
    }

    @Test
    void ensureTeamAndAdd_callsChatRoomProvisionerWhenPresent() {
        TeamService service = new TeamService(teamRepository, teamMemberRepository, Optional.of(chatProv));

        Project p = project();
        User u = applicant();
        when(teamRepository.findByProject_Id(10L)).thenReturn(Optional.empty());
        when(teamRepository.save(any(Team.class))).thenAnswer(inv -> {
            Team t = inv.getArgument(0);
            setId(t, 888L);
            return t;
        });
        when(teamMemberRepository.existsByTeam_IdAndUser_Id(888L, 2L)).thenReturn(false);
        when(chatProv.provisionTeamRoom(any(Team.class))).thenReturn(999L);

        Team team = service.ensureTeamAndAdd(p, u, Role.BACKEND);

        assertThat(team.getId()).isEqualTo(888L);
        verify(chatProv).provisionTeamRoom(team);
    }
}
