package com.devmatch.domain.chat.dto;

import com.devmatch.domain.chat.ChatRoom;
import com.devmatch.domain.chat.ChatRoomType;

public record ChatRoomSummaryResponse(
    Long id,
    ChatRoomType type,
    Long teamProjectId,
    Long lastReadMessageId
) {

    public static ChatRoomSummaryResponse from(ChatRoom room, Long lastReadMessageId) {
        return new ChatRoomSummaryResponse(
            room.getId(),
            room.getType(),
            room.getTeamProjectId(),
            lastReadMessageId
        );
    }
}
