package com.devmatch.domain.chat;

import com.devmatch.domain.user.User;

public final class ChatRoomFactory {

    private ChatRoomFactory() {
    }

    public static ChatRoom team(Long teamProjectId) {
        return ChatRoom.createTeamRoom(teamProjectId);
    }

    public static ChatRoom direct(User userA, User userB) {
        return ChatRoom.createDirectRoom(userA, userB);
    }
}
