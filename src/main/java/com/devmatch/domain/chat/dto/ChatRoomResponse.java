package com.devmatch.domain.chat.dto;

import com.devmatch.domain.chat.ChatRoom;
import com.devmatch.domain.chat.ChatRoomType;
import java.util.List;

public record ChatRoomResponse(
    Long id,
    ChatRoomType type,
    Long teamProjectId,
    List<Long> participantUserIds
) {

    public static ChatRoomResponse from(ChatRoom room, List<Long> participantUserIds) {
        return new ChatRoomResponse(
            room.getId(),
            room.getType(),
            room.getTeamProjectId(),
            participantUserIds
        );
    }
}
