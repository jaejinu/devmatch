package com.devmatch.domain.chat.dto;

import com.devmatch.domain.chat.ChatMessage;
import com.devmatch.domain.chat.MessageType;
import java.time.LocalDateTime;

public record ChatMessageResponse(
    Long id,
    Long roomId,
    Long senderId,
    String content,
    MessageType type,
    LocalDateTime createdAt
) {

    public static ChatMessageResponse from(ChatMessage m) {
        return new ChatMessageResponse(
            m.getId(),
            m.getChatRoom() == null ? null : m.getChatRoom().getId(),
            m.getSender() == null ? null : m.getSender().getId(),
            m.getContent(),
            m.getType(),
            m.getCreatedAt()
        );
    }
}
