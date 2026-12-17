package com.textrefiner.chatservice.dto;

import com.textrefiner.chatservice.entity.ChatMessage;

/** 메시지 전송 응답. 화면이 목록을 다시 조회하지 않아도 되도록 저장된 두 메시지를 함께 돌려준다. */
public record SendMessageResponse(ChatMessageResponse userMessage, ChatMessageResponse aiMessage) {

    public static SendMessageResponse of(ChatMessage userMessage, ChatMessage aiMessage) {
        return new SendMessageResponse(ChatMessageResponse.from(userMessage), ChatMessageResponse.from(aiMessage));
    }
}
