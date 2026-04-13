package com.devmatch.domain.chat;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatRoomParticipantRepository extends JpaRepository<ChatRoomParticipant, Long> {

    Optional<ChatRoomParticipant> findByChatRoom_IdAndUser_Id(Long chatRoomId, Long userId);

    List<ChatRoomParticipant> findAllByChatRoom_Id(Long chatRoomId);

    boolean existsByChatRoom_IdAndUser_Id(Long chatRoomId, Long userId);
}
