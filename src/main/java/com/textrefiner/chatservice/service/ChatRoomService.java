package com.textrefiner.chatservice.service;

import com.textrefiner.chatservice.client.UserServiceClient;
import com.textrefiner.chatservice.entity.ChatRoom;
import com.textrefiner.chatservice.exception.ChatRoomQuotaExceededException;
import com.textrefiner.chatservice.repository.ChatRoomRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatRoomService {

    private final ChatRoomRepository chatRoomRepository;
    private final UserServiceClient userServiceClient;

    /**
     * 대화창 생성. 원격 호출(user-service)을 DB 트랜잭션 안에 두지 않기 위해 이 메서드는 @Transactional이 아니다.
     *
     * 순서: 방을 먼저 저장 → user-service에서 쿼터 확보 → 쿼터 확보에 실패하면 방을 삭제(보상).
     * 방 저장이 실패하면 쿼터는 아직 소모되지 않았으므로, "방은 없는데 쿼터만 소모"되는 상황을 막는다.
     * (남는 한계: 쿼터 확보 요청이 user-service에서는 성공했는데 응답만 유실되면 방은 삭제되지만 쿼터는 1 소모된 채 남는다.)
     */
    public ChatRoom createRoom(String email, String relation) {
        String title = relation + "와의 대화창";
        ChatRoom room = chatRoomRepository.save(new ChatRoom(email, title, relation));

        try {
            userServiceClient.useChatRoom(email);
        } catch (RuntimeException e) {
            chatRoomRepository.deleteById(room.getId());
            // 무료 제공량 소진(403)은 의미 있는 오류로 변환, 그 외(타임아웃/서버 오류 등)는 그대로 전달
            if (e instanceof FeignException feign && feign.status() == 403) {
                throw new ChatRoomQuotaExceededException();
            }
            throw e;
        }
        return room;
    }

    // 2. 내 대화창 목록 조회 로직
    @Transactional(readOnly = true)
    public List<ChatRoom> getMyRooms(String email) {
        return chatRoomRepository.findByUserEmailOrderByCreatedAtDesc(email);
    }
}
