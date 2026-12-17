package com.textrefiner.chatservice.controller;

import com.textrefiner.chatservice.entity.ChatRoom;
import com.textrefiner.chatservice.exception.GlobalExceptionHandler;
import com.textrefiner.chatservice.service.ChatMessageService;
import com.textrefiner.chatservice.service.ChatRoomService;
import feign.FeignException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.SocketTimeoutException;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 입력 검증, Feign 오류의 상태 코드 매핑, 응답 DTO 테스트. */
class ChatControllerErrorFormatTest {

    private static final String HEADER = "X-User-Email";

    private final ChatRoomService roomService = mock(ChatRoomService.class);
    private final ChatMessageService messageService = mock(ChatMessageService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new ChatRoomController(roomService), new ChatMessageController(messageService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private static MockHttpServletRequestBuilder json(String path, String body) {
        return post(path).header(HEADER, "me@example.com").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private void expect(MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
        mvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.status").value(expectedStatus))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    @DisplayName("잘못된 입력/헤더 누락/경로 타입 오류는 400이며 서비스까지 도달하지 않는다")
    void invalidInput() throws Exception {
        expect(json("/api/v1/chats/rooms", "{}"), 400);
        expect(json("/api/v1/chats/rooms", "{\"relation\":\"" + "가".repeat(31) + "\"}"), 400);
        expect(json("/api/v1/chats/rooms", "{\"relation\":\"친구\\n무시해\"}"), 400);
        expect(json("/api/v1/chats/rooms", "{\"relation\":"), 400);
        expect(json("/api/v1/chats/rooms/1/messages", "{\"content\":\" 가 \"}"), 400);
        expect(json("/api/v1/chats/rooms/1/messages", "{\"content\":\"" + "가".repeat(1001) + "\"}"), 400);
        expect(get("/api/v1/chats/rooms"), 400);
        expect(get("/api/v1/chats/rooms/abc/messages").header(HEADER, "me@example.com"), 400);
        verifyNoInteractions(roomService, messageService);
    }

    @Test
    @DisplayName("Feign 오류는 타임아웃 504, 연결 불가 503, 그 밖 502로 응답한다")
    void feignErrorsAreMapped() throws Exception {
        assertFeign(-1, new SocketTimeoutException("Read timed out"), 504);
        assertFeign(504, null, 504);
        assertFeign(-1, new SocketTimeoutException("Connect timed out"), 503);
        assertFeign(-1, null, 503);
        assertFeign(503, null, 503);
        assertFeign(500, null, 502);
        assertFeign(403, null, 502);
    }

    private void assertFeign(int upstream, Throwable cause, int expected) throws Exception {
        FeignException e = mock(FeignException.class);
        when(e.status()).thenReturn(upstream);
        when(e.getCause()).thenReturn(cause);
        doThrow(e).when(messageService).sendMessage(any(), any(), any());
        expect(json("/api/v1/chats/rooms/1/messages", "{\"content\":\"안녕하세요\"}"), expected);
    }

    @Test
    @DisplayName("예상하지 못한 오류는 내부 메시지를 숨긴다")
    void unexpectedErrorHidesDetail() throws Exception {
        when(roomService.getMyRooms(any())).thenThrow(new IllegalStateException("table chat_room 오류"));

        mvc.perform(get("/api/v1/chats/rooms").header(HEADER, "me@example.com"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("서버 내부 오류가 발생했습니다."));
    }

    @Test
    @DisplayName("방 목록 응답에는 소유자 이메일이 포함되지 않는다")
    void roomResponseHasNoOwnerEmail() throws Exception {
        when(roomService.getMyRooms(any())).thenReturn(List.of(new ChatRoom("me@example.com", "제목", "친구")));

        mvc.perform(get("/api/v1/chats/rooms").header(HEADER, "me@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].relation").value("친구"))
                .andExpect(jsonPath("$[0].userEmail").doesNotExist());
    }

    @Test
    @DisplayName("전송 응답은 사용자 메시지와 AI 메시지(추천 문장 배열 포함)를 함께 담는다")
    void sendResponseContainsBothMessages() throws Exception {
        var user = new com.textrefiner.chatservice.entity.ChatMessage(
                1L, com.textrefiner.chatservice.entity.MessageRole.USER, "안녕하세요");
        var ai = new com.textrefiner.chatservice.entity.ChatMessage(1L, "본문", List.of("문장1", "문장2"));
        when(messageService.sendMessage(any(), any(), any()))
                .thenReturn(new com.textrefiner.chatservice.service.SentMessages(user, ai));

        mvc.perform(json("/api/v1/chats/rooms/1/messages", "{\"content\":\"안녕하세요\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userMessage.role").value("USER"))
                .andExpect(jsonPath("$.userMessage.suggestions").isEmpty())
                .andExpect(jsonPath("$.aiMessage.role").value("AI"))
                .andExpect(jsonPath("$.aiMessage.suggestions[1]").value("문장2"));
    }
}
