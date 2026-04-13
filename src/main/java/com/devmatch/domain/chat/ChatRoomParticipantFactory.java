package com.devmatch.domain.chat;

import com.devmatch.domain.user.User;

public final class ChatRoomParticipantFactory {

    private ChatRoomParticipantFactory() {
    }

    public static ChatRoomParticipant create(ChatRoom room, User user) {
        return ChatRoomParticipant.create(room, user);
    }
}
