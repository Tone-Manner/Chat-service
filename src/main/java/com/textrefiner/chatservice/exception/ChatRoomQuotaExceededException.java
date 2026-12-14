package com.textrefiner.chatservice.exception;

/** 무료 채팅방 제공량을 모두 사용했을 때 발생한다. */
public class ChatRoomQuotaExceededException extends RuntimeException {
    public ChatRoomQuotaExceededException() {
        super("무료 대화창 제공량(4개)을 모두 소진했습니다. 사용하지 않는 대화창을 삭제하거나 PRO로 업그레이드 해주세요.");
    }
}
