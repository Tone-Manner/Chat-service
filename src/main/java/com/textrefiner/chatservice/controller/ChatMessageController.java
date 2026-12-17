package com.textrefiner.chatservice.controller;

import com.textrefiner.chatservice.dto.ChatMessageResponse;
import com.textrefiner.chatservice.dto.SendMessageResponse;
import com.textrefiner.chatservice.service.SentMessages;
import com.textrefiner.chatservice.dto.MessageRequest;
import jakarta.validation.Valid;
import com.textrefiner.chatservice.entity.ChatMessage;
import com.textrefiner.chatservice.service.ChatMessageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chats/rooms/{roomId}/messages")
@RequiredArgsConstructor
public class ChatMessageController {

    // gateway가 JWT 검증 후 주입하는 헤더
    private static final String USER_EMAIL_HEADER = "X-User-Email";

    private final ChatMessageService chatMessageService;

    // 1. 특정 방에 메시지 보내기 (방 소유자만 가능)
    @PostMapping
    public ResponseEntity<SendMessageResponse> sendMessage(
            @PathVariable("roomId") Long roomId,
            @RequestHeader(USER_EMAIL_HEADER) String email,
            @Valid @RequestBody MessageRequest request) {

        SentMessages sent = chatMessageService.sendMessage(roomId, email, request);
        return ResponseEntity.ok(SendMessageResponse.of(sent.userMessage(), sent.aiMessage()));
    }

    // 2. 특정 방의 모든 대화 내역 불러오기 (방 소유자만 가능)
    @GetMapping
    public ResponseEntity<List<ChatMessageResponse>> getMessages(
            @PathVariable("roomId") Long roomId,
            @RequestHeader(USER_EMAIL_HEADER) String email) {

        List<ChatMessage> messages = chatMessageService.getMessages(roomId, email);
        return ResponseEntity.ok(messages.stream().map(ChatMessageResponse::from).toList());
    }
}
