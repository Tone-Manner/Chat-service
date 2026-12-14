package com.textrefiner.chatservice.dto;

import com.textrefiner.chatservice.entity.ChatRoom;

import java.time.LocalDateTime;

/** 채팅방 응답. 소유자 이메일 등 내부 필드는 내보내지 않는다. */
public record ChatRoomResponse(Long id, String title, String relation, LocalDateTime createdAt) {

    public static ChatRoomResponse from(ChatRoom room) {
        return new ChatRoomResponse(room.getId(), room.getTitle(), room.getRelation(), room.getCreatedAt());
    }
}
