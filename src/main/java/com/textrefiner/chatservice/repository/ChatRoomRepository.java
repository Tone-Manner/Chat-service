package com.textrefiner.chatservice.repository;

import com.textrefiner.chatservice.entity.ChatRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {
    // 내 이메일로 만들어진 방들을 최신순으로
    List<ChatRoom> findByUserEmailOrderByCreatedAtDescIdDesc(String userEmail);

    // 방 id와 소유자 이메일이 모두 일치하는 방만 조회 (타인의 방 접근 차단)
    Optional<ChatRoom> findByIdAndUserEmail(Long id, String userEmail);
}
