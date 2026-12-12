package com.textrefiner.chatservice.service;

import com.textrefiner.chatservice.client.UserServiceClient;
import com.textrefiner.chatservice.entity.ChatRoom;
import com.textrefiner.chatservice.exception.ChatRoomQuotaExceededException;
import com.textrefiner.chatservice.repository.ChatRoomRepository;
import feign.FeignException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 방 생성 순서(방 저장 → 쿼터 확보 → 실패 시 방 삭제) 단위 테스트. DB/Eureka 없이 실행된다. */
class ChatRoomServiceTest {

    private static final String EMAIL = "me@example.com";

    private final ChatRoomRepository roomRepository = mock(ChatRoomRepository.class);
    private final UserServiceClient userClient = mock(UserServiceClient.class);
    private final ChatRoomService service = new ChatRoomService(roomRepository, userClient);

    /** 저장 시 id(10)가 부여된 방을 돌려주도록 설정 */
    private void stubSavedRoom() {
        ChatRoom saved = mock(ChatRoom.class);
        when(saved.getId()).thenReturn(10L);
        when(roomRepository.save(any(ChatRoom.class))).thenReturn(saved);
    }

    private FeignException feignWithStatus(int status) {
        FeignException e = mock(FeignException.class);
        when(e.status()).thenReturn(status);
        return e;
    }

    @Test
    @DisplayName("성공 시 방을 먼저 저장하고 그 다음 쿼터를 확보하며, 방은 삭제되지 않는다")
    void savesRoomThenReservesQuota() {
        stubSavedRoom();

        ChatRoom room = service.createRoom(EMAIL, "직장 상사");

        assertThat(room).isNotNull();
        InOrder order = inOrder(roomRepository, userClient);
        order.verify(roomRepository).save(any(ChatRoom.class));
        order.verify(userClient).useChatRoom(EMAIL);
        verify(roomRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("쿼터 소진(403)이면 방을 삭제하고 ChatRoomQuotaExceededException을 던진다")
    void quotaExceededDeletesRoom() {
        stubSavedRoom();
        doThrow(feignWithStatus(403)).when(userClient).useChatRoom(EMAIL);

        assertThatThrownBy(() -> service.createRoom(EMAIL, "직장 상사"))
                .isInstanceOf(ChatRoomQuotaExceededException.class);

        verify(roomRepository).deleteById(10L);
    }

    @Test
    @DisplayName("user-service 오류/타임아웃이면 방을 삭제하고 원래 예외를 그대로 던진다")
    void otherFailureDeletesRoomAndRethrows() {
        stubSavedRoom();
        FeignException timeout = feignWithStatus(-1);
        doThrow(timeout).when(userClient).useChatRoom(EMAIL);

        assertThatThrownBy(() -> service.createRoom(EMAIL, "직장 상사")).isSameAs(timeout);

        verify(roomRepository).deleteById(10L);
    }

    @Test
    @DisplayName("방 저장이 실패하면 쿼터를 확보하지 않는다(쿼터만 소모되는 상황 방지)")
    void quotaIsNotReservedWhenRoomSaveFails() {
        when(roomRepository.save(any(ChatRoom.class))).thenThrow(new IllegalStateException("DB 오류"));

        assertThatThrownBy(() -> service.createRoom(EMAIL, "직장 상사")).isInstanceOf(IllegalStateException.class);

        verify(userClient, never()).useChatRoom(any());
    }
}
