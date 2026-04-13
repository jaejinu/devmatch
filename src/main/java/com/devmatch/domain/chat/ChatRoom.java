package com.devmatch.domain.chat;

import com.devmatch.common.entity.BaseEntity;
import com.devmatch.domain.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "chat_rooms")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChatRoomType type;

    /**
     * 팀 채팅방의 경우 team.project.id 를 저장하여 (Team 1:1 Project) idempotent 조회를 가능케 한다.
     * DIRECT 채팅방은 null.
     */
    @Column(name = "team_project_id", unique = true)
    private Long teamProjectId;

    @OneToMany(mappedBy = "chatRoom", fetch = FetchType.LAZY)
    private Set<ChatRoomParticipant> participants = new HashSet<>();

    /**
     * 팀 전용 채팅방 생성. teamProjectId 로 idempotency 보장.
     */
    public static ChatRoom createTeamRoom(Long teamProjectId) {
        ChatRoom room = new ChatRoom();
        room.type = ChatRoomType.TEAM;
        room.teamProjectId = teamProjectId;
        return room;
    }

    /**
     * 1:1 DIRECT 채팅방 생성. 참가자 등록은 호출측에서 별도 수행.
     */
    public static ChatRoom createDirectRoom(User userA, User userB) {
        if (userA == null || userB == null) {
            throw new IllegalArgumentException("both users required for direct room");
        }
        ChatRoom room = new ChatRoom();
        room.type = ChatRoomType.DIRECT;
        return room;
    }
}
