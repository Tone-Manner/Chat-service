package com.textrefiner.chatservice.service;

import com.textrefiner.chatservice.client.AiServiceClient;
import com.textrefiner.chatservice.dto.MessageRequest;
import com.textrefiner.chatservice.dto.ai.AiRefineRequest;
import com.textrefiner.chatservice.dto.ai.AiRefineResponse;
import com.textrefiner.chatservice.entity.ChatMessage;
import com.textrefiner.chatservice.entity.ChatRoom;
import com.textrefiner.chatservice.entity.MessageRole;
import com.textrefiner.chatservice.exception.AiResponseException;
import com.textrefiner.chatservice.exception.RoomNotFoundException;
import com.textrefiner.chatservice.repository.ChatMessageRepository;
import com.textrefiner.chatservice.repository.ChatRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private final ChatMessageRepository chatMessageRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final AiServiceClient aiServiceClient;
    private final TransactionOperations transactionOperations;

    /**
     * 메시지 전송 및 AI 응답 저장.
     *
     * AI 호출은 최대 35초가 걸리므로 DB 트랜잭션 안에 두지 않는다(커넥션 점유 방지).
     * 순서: 방 소유자 확인 → AI 호출(트랜잭션 없음) → 사용자 메시지와 AI 메시지를 하나의 짧은 트랜잭션으로 저장.
     * AI 호출이 실패하면 아무것도 저장되지 않는다(기존 동작 유지).
     */
    public ChatMessage sendMessage(Long roomId, String email, MessageRequest request) {
        // 0. 요청자의 방인지 먼저 확인 (타인의 방이면 아무것도 저장하지 않고 404)
        ChatRoom room = chatRoomRepository.findByIdAndUserEmail(roomId, email)
                .orElseThrow(RoomNotFoundException::new);

        // 1. 유저가 보낸 날것의 메시지 (생성 시각이 AI 응답보다 앞서도록 AI 호출 전에 만들어 둔다. 저장은 나중에)
        ChatMessage userMessage = new ChatMessage(roomId, MessageRole.USER, request.getContent());

        // 2. AI 서비스에게 보낼 데이터(주문서) 조립
        AiRefineRequest aiRequest = AiRefineRequest.builder()
                .text(request.getContent())   // 유저가 입력한 원본 문장
                .relation(room.getRelation()) // 이 방의 타겟 (예: "직장 상사")
                .build();

        // 3. AI 서비스에 전화 걸어서 다듬어진 문장 5개 받아오기 (트랜잭션 밖)
        AiRefineResponse aiResponse = aiServiceClient.refineText(aiRequest);
        List<String> texts = aiResponse == null ? null : aiResponse.getRefinedTexts();
        if (texts == null || texts.isEmpty()) {
            throw new AiResponseException();
        }

        // 4. 받아온 문장들을 화면에 띄우기 위해 하나의 말풍선 텍스트로 합치기
        StringBuilder aiReply = new StringBuilder("💡 추천하는 5가지 표현입니다:\n\n");
        for (int i = 0; i < texts.size(); i++) {
            aiReply.append(i + 1).append(". ").append(texts.get(i)).append("\n");
        }
        ChatMessage aiMessage = new ChatMessage(roomId, MessageRole.AI, aiReply.toString().trim());

        // 5. 두 메시지를 한 번에 저장 (짧은 트랜잭션)
        transactionOperations.executeWithoutResult(status -> {
            chatMessageRepository.save(userMessage);
            chatMessageRepository.save(aiMessage);
        });

        // 6. 프론트엔드에게는 유저 메시지 반환 (기존 리턴 방식 유지)
        return userMessage;
    }

    // 특정 방의 전체 대화 내역 불러오기
    @Transactional(readOnly = true)
    public List<ChatMessage> getMessages(Long roomId, String email) {
        chatRoomRepository.findByIdAndUserEmail(roomId, email)
                .orElseThrow(RoomNotFoundException::new);
        return chatMessageRepository.findByRoomIdOrderByCreatedAtAscIdAsc(roomId);
    }
}
