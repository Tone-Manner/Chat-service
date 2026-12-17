package com.textrefiner.chatservice.dto;

import com.textrefiner.chatservice.entity.ChatMessage;
import com.textrefiner.chatservice.entity.MessageRole;

import java.time.LocalDateTime;
import java.util.List;

/** suggestions: AI 메시지의 추천 문장 목록. 그 외에는 빈 배열(이때는 content를 표시한다). */
public record ChatMessageResponse(Long id, Long roomId, MessageRole role, String content,
                                  List<String> suggestions, LocalDateTime createdAt) {

    public static ChatMessageResponse from(ChatMessage message) {
        return new ChatMessageResponse(message.getId(), message.getRoomId(), message.getRole(),
                message.getContent(), message.getSuggestions(), message.getCreatedAt());
    }
}
