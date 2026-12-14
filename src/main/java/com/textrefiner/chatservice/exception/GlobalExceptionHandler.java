package com.textrefiner.chatservice.exception;

import com.textrefiner.chatservice.dto.ErrorResponse;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.SocketTimeoutException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // 0. 없는 방이거나 타인의 방 (존재 여부를 구분해서 알려주지 않는다)
    @ExceptionHandler(RoomNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleRoomNotFound(RoomNotFoundException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    // 무료 채팅방 제공량 소진
    @ExceptionHandler(ChatRoomQuotaExceededException.class)
    public ResponseEntity<ErrorResponse> handleQuotaExceeded(ChatRoomQuotaExceededException e) {
        return error(HttpStatus.FORBIDDEN, e.getMessage());
    }

    // 대상 설정이 현재 제한에 맞지 않는 예전 방
    @ExceptionHandler(UnusableRoomException.class)
    public ResponseEntity<ErrorResponse> handleUnusableRoom(UnusableRoomException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    // AI 서비스가 비어 있거나 올바르지 않은 응답을 준 경우
    @ExceptionHandler(AiResponseException.class)
    public ResponseEntity<ErrorResponse> handleAiResponse(AiResponseException e) {
        return error(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    // 1. 다른 마이크로서비스(user/ai)와의 통신 에러. 하위 서비스의 상태 코드를 그대로 노출하지 않고
    //    타임아웃 504, 연결 불가/혼잡 503, 그 밖의 잘못된 응답 502로 구분한다
    @ExceptionHandler(FeignException.class)
    public ResponseEntity<ErrorResponse> handleFeignException(FeignException e) {
        log.error("연동 서비스 호출 실패. status={}, type={}", e.status(), e.getClass().getSimpleName());

        if (e.status() == 504 || isReadTimeout(e.getCause())) {
            return error(HttpStatus.GATEWAY_TIMEOUT, "연동 서비스의 응답이 지연되고 있습니다. 잠시 후 다시 시도해주세요.");
        }
        if (e.status() == -1 || e.status() == 503) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, "연동 서비스를 일시적으로 사용할 수 없습니다. 잠시 후 다시 시도해주세요.");
        }
        return error(HttpStatus.BAD_GATEWAY, "연동 서비스 처리에 실패했습니다. 잠시 후 다시 시도해주세요.");
    }

    // 2. 그 외 채팅 서비스 내부에서 터지는 알 수 없는 에러들 (내부 메시지는 로그로만)
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneralException(Exception e) {
        log.error("처리하지 못한 예외", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다.");
    }

    // 입력값 검증 실패: 첫 번째 메시지를 전달
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String message = ex.getBindingResult().getAllErrors().get(0).getDefaultMessage();
        return handleExceptionInternal(ex, new ErrorResponse(status.value(), message), headers, status, request);
    }

    // 잘못된 JSON, 헤더 누락, 지원하지 않는 메서드 등 스프링 MVC 표준 예외도 같은 형식으로 응답
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // 직렬화 실패처럼 부모 클래스가 처리하는 5xx도 원인을 남긴다
        if (status.is5xxServerError()) {
            log.error("처리하지 못한 예외", ex);
        }
        Object response = body instanceof ErrorResponse ? body : new ErrorResponse(status.value(), defaultMessage(status));
        return new ResponseEntity<>(response, headers, status);
    }

    // 연결 타임아웃도 SocketTimeoutException이지만 "연결 불가(503)"로 본다
    private static boolean isReadTimeout(Throwable cause) {
        return cause instanceof SocketTimeoutException
                && !String.valueOf(cause.getMessage()).toLowerCase().startsWith("connect");
    }

    private static String defaultMessage(HttpStatusCode status) {
        return switch (status.value()) {
            case 404 -> "요청하신 주소를 찾을 수 없습니다.";
            case 405 -> "지원하지 않는 요청 방식입니다.";
            case 415 -> "지원하지 않는 Content-Type입니다.";
            default -> status.is4xxClientError() ? "요청 형식이 올바르지 않습니다." : "서버 내부 오류가 발생했습니다.";
        };
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(status.value(), message));
    }
}
