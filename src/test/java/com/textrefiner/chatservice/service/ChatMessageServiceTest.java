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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 채팅 메시지 서비스 단위 테스트. DB/Eureka 없이 실행된다. */
class ChatMessageServiceTest {

    private static final String EMAIL = "me@example.com";

    private final ChatMessageRepository messageRepository = mock(ChatMessageRepository.class);
    private final ChatRoomRepository roomRepository = mock(ChatRoomRepository.class);
    private final AiServiceClient aiClient = mock(AiServiceClient.class);
    // 트랜잭션 없이 그대로 실행하는 구현(실제 트랜잭션 경계는 통합 환경에서 확인)
    private final ChatMessageService service = new ChatMessageService(
            messageRepository, roomRepository, aiClient, TransactionOperations.withoutTransaction());

    private MessageRequest request(String content) {
        MessageRequest request = mock(MessageRequest.class);
        when(request.getContent()).thenReturn(content);
        return request;
    }

    // ---- 소유자 검증(IDOR) ----

    @Test
    @DisplayName("타인의 방에는 메시지를 보낼 수 없고, 아무것도 저장/호출되지 않는다")
    void sendMessageToOthersRoomIsRejected() {
        when(roomRepository.findByIdAndUserEmail(1L, "attacker@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.sendMessage(1L, "attacker@example.com", request("안녕")))
                .isInstanceOf(RoomNotFoundException.class);

        verify(messageRepository, never()).save(any());
        verifyNoInteractions(aiClient);
    }

    @Test
    @DisplayName("타인의 방 대화 내역은 조회할 수 없다")
    void getMessagesOfOthersRoomIsRejected() {
        when(roomRepository.findByIdAndUserEmail(1L, "attacker@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMessages(1L, "attacker@example.com"))
                .isInstanceOf(RoomNotFoundException.class);

        verify(messageRepository, never()).findByRoomIdOrderByCreatedAtAscIdAsc(any());
    }

    // ---- 2단계: 트랜잭션 분리/AI 응답 처리 ----

    @Test
    @DisplayName("AI 호출이 끝난 뒤에 사용자/AI 메시지를 순서대로 저장하고 사용자 메시지를 반환한다")
    void savesBothMessagesAfterAiCall() {
        when(roomRepository.findByIdAndUserEmail(1L, EMAIL))
                .thenReturn(Optional.of(new ChatRoom(EMAIL, "직장 상사와의 대화창", "직장 상사")));
        when(aiClient.refineText(any(AiRefineRequest.class)))
                .thenReturn(new AiRefineResponse(List.of("문장1", "문장2")));

        SentMessages result = service.sendMessage(1L, EMAIL, request("보고서 늦어서 죄송해요"));

        InOrder order = inOrder(aiClient, messageRepository);
        order.verify(aiClient).refineText(any(AiRefineRequest.class));
        ArgumentCaptor<ChatMessage> saved = ArgumentCaptor.forClass(ChatMessage.class);
        order.verify(messageRepository, org.mockito.Mockito.times(2)).save(saved.capture());

        assertThat(saved.getAllValues()).extracting(ChatMessage::getRole)
                .containsExactly(MessageRole.USER, MessageRole.AI);
        assertThat(saved.getAllValues().get(1).getContent()).contains("1. 문장1").contains("2. 문장2");
        assertThat(result.userMessage().getRole()).isEqualTo(MessageRole.USER);
        assertThat(result.userMessage().getSuggestions()).isEmpty();
        assertThat(result.aiMessage().getSuggestions()).containsExactly("문장1", "문장2");
        assertThat(result.userMessage().getContent()).isEqualTo("보고서 늦어서 죄송해요");
    }

    @Test
    @DisplayName("AI 호출이 실패하면 아무 메시지도 저장되지 않는다")
    void nothingIsSavedWhenAiCallFails() {
        when(roomRepository.findByIdAndUserEmail(1L, EMAIL))
                .thenReturn(Optional.of(new ChatRoom(EMAIL, "t", "r")));
        when(aiClient.refineText(any(AiRefineRequest.class))).thenThrow(new IllegalStateException("AI 다운"));

        assertThatThrownBy(() -> service.sendMessage(1L, EMAIL, request("안녕하세요")))
                .isInstanceOf(IllegalStateException.class);

        verify(messageRepository, never()).save(any());
    }

    @Test
    @DisplayName("AI 응답이 null이거나 비어 있으면 AiResponseException이며 아무것도 저장되지 않는다")
    void emptyAiResponseIsRejected() {
        when(roomRepository.findByIdAndUserEmail(1L, EMAIL))
                .thenReturn(Optional.of(new ChatRoom(EMAIL, "t", "r")));

        when(aiClient.refineText(any(AiRefineRequest.class))).thenReturn(null);
        assertThatThrownBy(() -> service.sendMessage(1L, EMAIL, request("안녕하세요")))
                .isInstanceOf(AiResponseException.class);

        when(aiClient.refineText(any(AiRefineRequest.class))).thenReturn(new AiRefineResponse(null));
        assertThatThrownBy(() -> service.sendMessage(1L, EMAIL, request("안녕하세요")))
                .isInstanceOf(AiResponseException.class);

        when(aiClient.refineText(any(AiRefineRequest.class))).thenReturn(new AiRefineResponse(List.of()));
        assertThatThrownBy(() -> service.sendMessage(1L, EMAIL, request("안녕하세요")))
                .isInstanceOf(AiResponseException.class);

        verify(messageRepository, never()).save(any());
    }

    @Test
    @DisplayName("검증 도입 전에 만든 방(relation이 비었거나 제한 위반)은 AI를 호출하지 않고 삭제를 안내한다")
    void legacyRoomWithInvalidRelationIsRejected() {
        for (String relation : new String[]{null, "친구!", "가".repeat(31)}) {
            when(roomRepository.findByIdAndUserEmail(1L, EMAIL))
                    .thenReturn(Optional.of(new ChatRoom(EMAIL, "t", relation)));

            assertThatThrownBy(() -> service.sendMessage(1L, EMAIL, request("안녕하세요")))
                    .isInstanceOf(com.textrefiner.chatservice.exception.UnusableRoomException.class)
                    .hasMessageContaining("삭제하고 새로");
        }
        verifyNoInteractions(aiClient);
        verify(messageRepository, never()).save(any());
    }

    @Test
    @DisplayName("ai-service의 502는 문장을 바꿔 보라는 AiResponseException이 된다")
    void aiBadGatewayBecomesAiResponseException() {
        when(roomRepository.findByIdAndUserEmail(1L, EMAIL))
                .thenReturn(Optional.of(new ChatRoom(EMAIL, "t", "친구")));
        feign.FeignException badGateway = mock(feign.FeignException.class);
        when(badGateway.status()).thenReturn(502);
        when(aiClient.refineText(any(AiRefineRequest.class))).thenThrow(badGateway);

        assertThatThrownBy(() -> service.sendMessage(1L, EMAIL, request("안녕하세요")))
                .isInstanceOf(AiResponseException.class)
                .hasMessageContaining("문장을 바꾸거나");
    }
}
