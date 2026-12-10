package com.textrefiner.chatservice.service;

import com.textrefiner.chatservice.client.AiServiceClient;
import com.textrefiner.chatservice.dto.MessageRequest;
import com.textrefiner.chatservice.exception.RoomNotFoundException;
import com.textrefiner.chatservice.repository.ChatMessageRepository;
import com.textrefiner.chatservice.repository.ChatRoomRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 타인의 채팅방 접근(IDOR) 회귀 테스트. DB/Eureka 없이 실행된다. */
class ChatMessageServiceTest {

    private final ChatMessageRepository messageRepository = mock(ChatMessageRepository.class);
    private final ChatRoomRepository roomRepository = mock(ChatRoomRepository.class);
    private final AiServiceClient aiClient = mock(AiServiceClient.class);
    private final ChatMessageService service =
            new ChatMessageService(messageRepository, roomRepository, aiClient);

    @Test
    @DisplayName("타인의 방에는 메시지를 보낼 수 없고, 아무것도 저장/호출되지 않는다")
    void sendMessageToOthersRoomIsRejected() {
        when(roomRepository.findByIdAndUserEmail(1L, "attacker@example.com")).thenReturn(Optional.empty());
        MessageRequest request = mock(MessageRequest.class);

        assertThatThrownBy(() -> service.sendMessage(1L, "attacker@example.com", request))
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

        verify(messageRepository, never()).findByRoomIdOrderByCreatedAtAsc(any());
    }
}
