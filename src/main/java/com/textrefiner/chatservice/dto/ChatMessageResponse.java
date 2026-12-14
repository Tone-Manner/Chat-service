package com.textrefiner.chatservice.dto;

import com.textrefiner.chatservice.entity.ChatMessage;
import com.textrefiner.chatservice.entity.MessageRole;

import java.time.LocalDateTime;

public record ChatMessageResponse(Long id, Long roomId, MessageRole role, String content, LocalDateTime createdAt) {

    public static ChatMessageResponse from(ChatMessage message) {
        return new ChatMessageResponse(message.getId(), message.getRoomId(), message.getRole(),
                message.getContent(), message.getCreatedAt());
    }
}
