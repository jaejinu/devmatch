package com.devmatch.domain.chat;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    Optional<ChatRoom> findByTeamProjectId(Long teamProjectId);

    Page<ChatRoom> findAllByParticipants_User_Id(Long userId, Pageable pageable);
}
