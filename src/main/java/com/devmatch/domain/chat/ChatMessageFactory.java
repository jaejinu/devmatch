package com.devmatch.domain.chat;

import com.devmatch.domain.user.User;

public final class ChatMessageFactory {

    private ChatMessageFactory() {
    }

    public static ChatMessage create(ChatRoom room, User sender, String content, MessageType type) {
        return ChatMessage.create(room, sender, content, type);
    }
}
