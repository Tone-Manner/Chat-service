package com.textrefiner.chatservice.exception;

/** AI 서비스가 비어 있거나 올바르지 않은 응답을 돌려줬을 때 발생한다. */
public class AiResponseException extends RuntimeException {
    public AiResponseException() {
        super("AI가 올바른 결과를 만들지 못했습니다. 문장을 바꾸거나 잠시 후 다시 시도해주세요.");
    }
}
