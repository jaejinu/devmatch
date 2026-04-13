package com.devmatch.domain.chat;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    Page<ChatMessage> findAllByChatRoom_Id(Long chatRoomId, Pageable pageable);

    Slice<ChatMessage> findAllByChatRoom_IdAndIdLessThan(Long chatRoomId, Long beforeId, Pageable pageable);

    List<ChatMessage> findAllByChatRoom_IdOrderByIdDesc(Long chatRoomId, Pageable pageable);
}
