package com.textrefiner.chatservice.controller;

import com.textrefiner.chatservice.dto.ChatRoomCreateRequest;
import com.textrefiner.chatservice.dto.ChatRoomResponse;
import jakarta.validation.Valid;
import com.textrefiner.chatservice.entity.ChatRoom;
import com.textrefiner.chatservice.service.ChatRoomService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/chats/rooms")
@RequiredArgsConstructor
public class ChatRoomController {

    private final ChatRoomService chatRoomService;

    // 1. 방 생성 API (이메일은 gateway가 JWT 검증 후 주입한 X-User-Email 헤더 사용)
    @PostMapping
    public ResponseEntity<ChatRoomResponse> createRoom(
            @RequestHeader("X-User-Email") String email,
            @Valid @RequestBody ChatRoomCreateRequest request) {

        ChatRoom room = chatRoomService.createRoom(email, request.getRelation());

        return ResponseEntity.ok(ChatRoomResponse.from(room));
    }

    // 2. 내 방 목록 조회 API
    @GetMapping
    public ResponseEntity<List<ChatRoomResponse>> getMyRooms(@RequestHeader("X-User-Email") String email) {
        List<ChatRoom> rooms = chatRoomService.getMyRooms(email);
        return ResponseEntity.ok(rooms.stream().map(ChatRoomResponse::from).toList());
    }

    // 3. 방 삭제 API (방 소유자만. 삭제하면 쿼터가 반환된다)
    @DeleteMapping("/{roomId}")
    public ResponseEntity<Void> deleteRoom(
            @PathVariable("roomId") Long roomId,
            @RequestHeader("X-User-Email") String email) {
        chatRoomService.deleteRoom(email, roomId);
        return ResponseEntity.noContent().build();
    }
}
