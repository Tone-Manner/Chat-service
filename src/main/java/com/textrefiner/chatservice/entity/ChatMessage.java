package com.textrefiner.chatservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(indexes = @Index(name = "idx_chat_message_room", columnList = "room_id, created_at"))
@Getter
@NoArgsConstructor
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long roomId; // 이 메시지가 어느 방에 속해있는지 (ChatRoom의 ID)

    @Enumerated(EnumType.STRING)
    private MessageRole role; // USER 인지 AI 인지

    @Column(columnDefinition = "TEXT") // 문자가 길어질 수 있으니 TEXT 타입으로!
    private String content; // 내용

    // AI 메시지의 추천 문장(카드/복사용). 사용자 메시지와 이 컬럼 도입 전의 AI 메시지는 비어 있다
    @Convert(converter = StringListJsonConverter.class)
    @Column(columnDefinition = "TEXT")
    private List<String> suggestions = List.of();

    private LocalDateTime createdAt;

    public ChatMessage(Long roomId, MessageRole role, String content) {
        this.roomId = roomId;
        this.role = role;
        this.content = content;
        this.createdAt = LocalDateTime.now();
        this.suggestions = List.of();
    }

    // 추천 문장을 함께 갖는 AI 메시지
    public ChatMessage(Long roomId, String content, List<String> suggestions) {
        this(roomId, MessageRole.AI, content);
        this.suggestions = List.copyOf(suggestions);
    }
}
