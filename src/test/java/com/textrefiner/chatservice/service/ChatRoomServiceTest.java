package com.textrefiner.chatservice.service;

import com.textrefiner.chatservice.client.UserServiceClient;
import com.textrefiner.chatservice.entity.ChatRoom;
import com.textrefiner.chatservice.exception.ChatRoomQuotaExceededException;
import com.textrefiner.chatservice.exception.RoomNotFoundException;
import com.textrefiner.chatservice.repository.ChatMessageRepository;
import com.textrefiner.chatservice.repository.ChatRoomRepository;
import feign.FeignException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.support.TransactionOperations;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 방 생성/삭제의 쿼터 보상 흐름 단위 테스트. DB/Eureka 없이 실행된다. */
class ChatRoomServiceTest {

    private static final String EMAIL = "me@example.com";

    private final ChatRoomRepository roomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository messageRepository = mock(ChatMessageRepository.class);
    private final UserServiceClient userClient = mock(UserServiceClient.class);
    private final ChatRoomService service = new ChatRoomService(
            roomRepository, messageRepository, userClient, TransactionOperations.withoutTransaction());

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

    // ---- 생성 ----

    @Test
    @DisplayName("성공 시 방을 먼저 저장하고 방 id로 쿼터를 확보하며, 방은 삭제되지 않는다")
    void savesRoomThenReservesQuotaByRoomId() {
        stubSavedRoom();

        ChatRoom room = service.createRoom(EMAIL, "직장 상사");

        assertThat(room).isNotNull();
        InOrder order = inOrder(roomRepository, userClient);
        order.verify(roomRepository).save(any(ChatRoom.class));
        order.verify(userClient).reserveChatRoomQuota(10L, EMAIL);
        verify(roomRepository, never()).deleteById(any());
        verify(userClient, never()).releaseChatRoomQuota(anyLong(), anyString());
    }

    @Test
    @DisplayName("쿼터 소진(403)이면 방을 삭제하고 ChatRoomQuotaExceededException을 던지며, 반환 호출은 하지 않는다")
    void quotaExceededDeletesRoomWithoutRelease() {
        stubSavedRoom();
        doThrow(feignWithStatus(403)).when(userClient).reserveChatRoomQuota(10L, EMAIL);

        assertThatThrownBy(() -> service.createRoom(EMAIL, "직장 상사"))
                .isInstanceOf(ChatRoomQuotaExceededException.class);

        verify(roomRepository).deleteById(10L);
        verify(userClient, never()).releaseChatRoomQuota(anyLong(), anyString());
    }

    @Test
    @DisplayName("타임아웃처럼 확보 여부가 불확실한 실패면 방을 삭제하고 쿼터를 멱등 반환한 뒤 원래 예외를 던진다")
    void ambiguousFailureDeletesRoomAndReleasesQuota() {
        stubSavedRoom();
        FeignException timeout = feignWithStatus(-1);
        doThrow(timeout).when(userClient).reserveChatRoomQuota(10L, EMAIL);

        assertThatThrownBy(() -> service.createRoom(EMAIL, "직장 상사")).isSameAs(timeout);

        verify(roomRepository).deleteById(10L);
        verify(userClient).releaseChatRoomQuota(10L, EMAIL);
    }

    @Test
    @DisplayName("보상(반환) 호출까지 실패해도 원래 예외가 그대로 전달된다")
    void releaseFailureDoesNotMaskOriginalException() {
        stubSavedRoom();
        FeignException timeout = feignWithStatus(-1);
        doThrow(timeout).when(userClient).reserveChatRoomQuota(10L, EMAIL);
        doThrow(new IllegalStateException("user-service 다운")).when(userClient).releaseChatRoomQuota(10L, EMAIL);

        assertThatThrownBy(() -> service.createRoom(EMAIL, "직장 상사")).isSameAs(timeout);

        verify(roomRepository).deleteById(10L);
    }

    @Test
    @DisplayName("방 저장이 실패하면 쿼터를 확보하지 않는다")
    void quotaIsNotReservedWhenRoomSaveFails() {
        when(roomRepository.save(any(ChatRoom.class))).thenThrow(new IllegalStateException("DB 오류"));

        assertThatThrownBy(() -> service.createRoom(EMAIL, "직장 상사")).isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(userClient);
    }

    // ---- 삭제 ----

    @Test
    @DisplayName("방 삭제 시 쿼터를 반환한 뒤 메시지와 방을 삭제한다")
    void deleteReleasesQuotaThenDeletesMessagesAndRoom() {
        when(roomRepository.findByIdAndUserEmail(10L, EMAIL)).thenReturn(Optional.of(mock(ChatRoom.class)));

        service.deleteRoom(EMAIL, 10L);

        InOrder order = inOrder(userClient, messageRepository, roomRepository);
        order.verify(userClient).releaseChatRoomQuota(10L, EMAIL);
        order.verify(messageRepository).deleteAllByRoomId(10L);
        order.verify(roomRepository).deleteById(10L);
    }

    @Test
    @DisplayName("타인의 방은 삭제할 수 없고 쿼터 반환/삭제 모두 일어나지 않는다")
    void cannotDeleteOthersRoom() {
        when(roomRepository.findByIdAndUserEmail(10L, "attacker@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteRoom("attacker@example.com", 10L))
                .isInstanceOf(RoomNotFoundException.class);

        verifyNoInteractions(userClient);
        verify(roomRepository, never()).deleteById(any());
        verify(messageRepository, never()).deleteAllByRoomId(any());
    }

    @Test
    @DisplayName("쿼터 반환이 실패하면 방을 삭제하지 않는다(같은 삭제 요청을 다시 보내면 된다)")
    void roomIsKeptWhenQuotaReleaseFails() {
        when(roomRepository.findByIdAndUserEmail(10L, EMAIL)).thenReturn(Optional.of(mock(ChatRoom.class)));
        doThrow(new IllegalStateException("user-service 다운")).when(userClient).releaseChatRoomQuota(10L, EMAIL);

        assertThatThrownBy(() -> service.deleteRoom(EMAIL, 10L)).isInstanceOf(IllegalStateException.class);

        verify(roomRepository, never()).deleteById(any());
        verify(messageRepository, never()).deleteAllByRoomId(any());
    }
}
