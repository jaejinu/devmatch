package com.devmatch.domain.chat;

import com.devmatch.common.entity.BaseEntity;
import com.devmatch.domain.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(
    name = "chat_room_participants",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_chat_room_participant",
        columnNames = {"chat_room_id", "user_id"})
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoomParticipant extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chat_room_id")
    private ChatRoom chatRoom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "joined_at", nullable = false)
    private LocalDateTime joinedAt;

    @Column(name = "last_read_message_id")
    private Long lastReadMessageId;

    public static ChatRoomParticipant create(ChatRoom room, User user) {
        ChatRoomParticipant p = new ChatRoomParticipant();
        p.chatRoom = room;
        p.user = user;
        p.joinedAt = LocalDateTime.now();
        return p;
    }

    /**
     * 읽음 커서 갱신. 새 messageId 가 현재 값보다 작거나 같으면 무시 (monotonic).
     */
    public void updateLastRead(Long messageId) {
        if (messageId == null) {
            return;
        }
        if (lastReadMessageId == null || messageId > lastReadMessageId) {
            this.lastReadMessageId = messageId;
        }
    }
}
