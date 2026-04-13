package com.devmatch.domain.chat.event;

public record ChatMessageSentEvent(Long roomId, Long messageId, Long senderId) {
}
