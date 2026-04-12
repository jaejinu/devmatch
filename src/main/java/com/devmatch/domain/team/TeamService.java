package com.devmatch.domain.team;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.domain.project.Project;
import com.devmatch.domain.team.dto.TeamResponse;
import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.User;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 팀 엔티티 라이프사이클 관리. Application 수락 시 자동 생성 + 멤버 추가 + ChatRoomProvisioner 훅.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeamService {

    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final Optional<ChatRoomProvisioner> chatRoomProvisioner;

    /**
     * Application 수락 시 호출. 프로젝트에 팀이 없으면 생성하고, 지원자를 팀 멤버로 추가한다.
     * P6 의 {@link ChatRoomProvisioner} 가 빈으로 등록되어 있으면 채팅방 프로비저닝을 트리거한다.
     *
     * @return 처리된 팀
     */
    @Transactional
    public Team ensureTeamAndAdd(Project project, User user, Role role) {
        if (project == null || user == null || role == null) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "project/user/role required");
        }
        Team team = teamRepository.findByProject_Id(project.getId())
            .orElseGet(() -> teamRepository.save(TeamFactory.create(project)));

        boolean alreadyMember = teamMemberRepository.existsByTeam_IdAndUser_Id(team.getId(), user.getId());
        if (alreadyMember) {
            log.debug("User {} is already a member of team {}", user.getId(), team.getId());
            return team;
        }

        TeamMember member = TeamMemberFactory.create(team, user, role);
        teamMemberRepository.save(member);

        chatRoomProvisioner.ifPresentOrElse(
            prov -> {
                Long chatRoomId = prov.provisionTeamRoom(team);
                log.info("Provisioned chat room {} for team {}", chatRoomId, team.getId());
            },
            () -> log.debug("ChatRoomProvisioner not registered (P6 pending) — skipping chat room setup for team {}",
                team.getId())
        );
        return team;
    }

    public TeamResponse findByProjectId(Long projectId) {
        Team team = teamRepository.findByProject_Id(projectId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND,
                "team not found for project: " + projectId));
        // force load members
        team.getMembers().size();
        return TeamResponse.of(team);
    }

    public Optional<Team> findRawByProjectId(Long projectId) {
        return teamRepository.findByProject_Id(projectId);
    }
}
