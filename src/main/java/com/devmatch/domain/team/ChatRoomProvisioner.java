package com.devmatch.domain.team;

/**
 * P6 가 구현: 팀이 새로 형성되었을 때 팀 전용 채팅방을 프로비저닝. P3 에서는 인터페이스만
 * 공개하고 {@code Optional<ChatRoomProvisioner>} 로 주입받아, 미구현 상태에서도 정상 동작한다.
 */
public interface ChatRoomProvisioner {

    /**
     * 지정된 팀에 대응하는 채팅방을 생성(또는 find-or-create)하고, 채팅방 ID 를 반환한다.
     */
    Long provisionTeamRoom(Team team);
}
