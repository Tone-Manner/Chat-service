package com.textrefiner.chatservice.exception;

/** 입력 검증을 도입하기 전에 만들어져 대상(relation)이 현재 제한에 맞지 않는 방에 메시지를 보낼 때 발생한다. */
public class UnusableRoomException extends RuntimeException {
    public UnusableRoomException() {
        super("이 대화창은 대상 설정이 올바르지 않아 메시지를 보낼 수 없습니다. 대화창을 삭제하고 새로 만들어주세요.");
    }
}
