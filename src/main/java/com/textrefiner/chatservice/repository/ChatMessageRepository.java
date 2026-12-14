package com.textrefiner.chatservice.repository;

import com.textrefiner.chatservice.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    // 특정 방의 대화 내역을 시간순(과거->최신)으로 정렬해서 가져오기
    List<ChatMessage> findByRoomIdOrderByCreatedAtAscIdAsc(Long roomId);

    // 방 삭제 시 그 방의 모든 메시지를 한 번에 삭제
    @Modifying
    @Query("delete from ChatMessage m where m.roomId = :roomId")
    void deleteAllByRoomId(@Param("roomId") Long roomId);
}
