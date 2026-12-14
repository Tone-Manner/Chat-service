package com.textrefiner.chatservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class MessageRequest {
    // ai-service RefineRequest의 text 제한과 같아야 한다
    @NotBlank(message = "다듬을 문장을 입력해주세요.")
    @Size(max = 1000, message = "다듬을 문장은 1000자 이하여야 합니다.")
    @Pattern(regexp = "(?s)\\s*\\S.*\\S\\s*", message = "다듬을 문장이 너무 짧습니다. 2글자 이상 입력해주세요.")
    private String content; // 유저가 다듬어 달라고 보낼 원본 텍스트
}
