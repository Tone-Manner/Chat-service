package com.textrefiner.chatservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;

// name 에는 Eureka에 등록된 유저 서비스의 이름과 동일하게 작성
@FeignClient(name = "user-service")
public interface UserServiceClient {

    // 채팅방 쿼터 확보. roomId 기준으로 멱등하므로 응답이 유실돼도 같은 요청을 다시 보내도 된다. 무료 한도 초과면 403
    // (gateway에 라우트가 없는 내부 경로 — 외부에서는 호출할 수 없다)
    @PostMapping("/internal/chat-rooms/{roomId}/quota")
    void reserveChatRoomQuota(@PathVariable("roomId") Long roomId, @RequestHeader("X-User-Email") String email);

    // 채팅방 쿼터 반환(방 삭제/생성 실패 보상). 멱등: 이미 반환됐거나 기록이 없으면 아무 일도 하지 않는다
    @DeleteMapping("/internal/chat-rooms/{roomId}/quota")
    void releaseChatRoomQuota(@PathVariable("roomId") Long roomId, @RequestHeader("X-User-Email") String email);
}
