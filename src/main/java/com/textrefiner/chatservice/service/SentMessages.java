package com.textrefiner.chatservice.service;

import com.textrefiner.chatservice.entity.ChatMessage;

/** 한 번의 전송으로 저장된 사용자 메시지와 AI 메시지 */
public record SentMessages(ChatMessage userMessage, ChatMessage aiMessage) {
}
