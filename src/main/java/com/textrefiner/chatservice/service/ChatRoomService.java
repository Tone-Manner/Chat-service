package com.textrefiner.chatservice.service;

import com.textrefiner.chatservice.client.UserServiceClient;
import com.textrefiner.chatservice.entity.ChatRoom;
import com.textrefiner.chatservice.exception.ChatRoomQuotaExceededException;
import com.textrefiner.chatservice.exception.RoomNotFoundException;
import com.textrefiner.chatservice.repository.ChatMessageRepository;
import com.textrefiner.chatservice.repository.ChatRoomRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatRoomService {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final UserServiceClient userServiceClient;
    private final TransactionOperations transactionOperations;

    /**
     * 대화창 생성. 원격 호출(user-service)을 DB 트랜잭션 안에 두지 않기 위해 이 메서드는 @Transactional이 아니다.
     *
     * 순서: 방을 먼저 저장 → user-service에서 쿼터 확보(방 id 기준 멱등) → 실패하면 방을 삭제하고 쿼터 반환(보상).
     * 쿼터 확보가 user-service에서는 성공했는데 응답만 유실된 경우에도, 방 id 기준으로 반환을 요청하므로
     * 쿼터가 새지 않는다(반환은 멱등이라 실제로 확보되지 않았다면 아무 일도 하지 않는다).
     */
    public ChatRoom createRoom(String email, String relation) {
        String title = relation + "와의 대화창";
        ChatRoom room = chatRoomRepository.save(new ChatRoom(email, title, relation));

        try {
            userServiceClient.reserveChatRoomQuota(room.getId(), email);
        } catch (RuntimeException e) {
            chatRoomRepository.deleteById(room.getId());

            // 무료 제공량 소진(403)은 쿼터가 확보되지 않았음이 확실하므로 반환이 필요 없다
            if (e instanceof FeignException feign && feign.status() == 403) {
                throw new ChatRoomQuotaExceededException();
            }
            // 그 외(타임아웃/서버 오류 등)는 확보 여부가 불확실하므로 멱등 반환으로 정리하고 원래 예외를 전달
            releaseQuotaQuietly(room.getId(), email);
            throw e;
        }
        return room;
    }

    /**
     * 대화창 삭제(방 소유자만). 삭제하면 쿼터가 반환되어 무료 회원이 새 방을 만들 수 있다.
     *
     * 순서: 소유자 확인 → 쿼터 반환(멱등, 원격 호출은 트랜잭션 밖) → 메시지와 방을 한 트랜잭션으로 삭제.
     * 반환이 실패하면(user-service 장애) 예외가 나가고 방은 그대로 남으므로, 같은 삭제 요청을 다시 보내면 된다.
     */
    public void deleteRoom(String email, Long roomId) {
        chatRoomRepository.findByIdAndUserEmail(roomId, email)
                .orElseThrow(RoomNotFoundException::new);

        userServiceClient.releaseChatRoomQuota(roomId, email);

        transactionOperations.executeWithoutResult(status -> {
            chatMessageRepository.deleteAllByRoomId(roomId);
            chatRoomRepository.deleteById(roomId);
        });
    }

    // 2. 내 대화창 목록 조회 로직
    @Transactional(readOnly = true)
    public List<ChatRoom> getMyRooms(String email) {
        return chatRoomRepository.findByUserEmailOrderByCreatedAtDescIdDesc(email);
    }

    // 보상 호출 실패는 원래 오류를 가리지 않도록 로그만 남긴다(이 경우에만 쿼터가 남을 수 있다: user-service가 계속 불가할 때)
    private void releaseQuotaQuietly(Long roomId, String email) {
        try {
            userServiceClient.releaseChatRoomQuota(roomId, email);
        } catch (RuntimeException releaseFailure) {
            log.warn("채팅방 쿼터 반환 보상 실패. roomId={}, email={}: {}", roomId, email, releaseFailure.getMessage());
        }
    }
}
