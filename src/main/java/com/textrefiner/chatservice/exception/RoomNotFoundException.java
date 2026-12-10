package com.textrefiner.chatservice.exception;

/**
 * 채팅방이 없거나 요청자의 방이 아닐 때 발생한다.
 * 타인의 방 존재 여부를 노출하지 않도록 두 경우를 구분하지 않고 404로 처리한다.
 */
public class RoomNotFoundException extends RuntimeException {
    public RoomNotFoundException() {
        super("채팅방을 찾을 수 없습니다.");
    }
}
