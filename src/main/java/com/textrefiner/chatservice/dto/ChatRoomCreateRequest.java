package com.textrefiner.chatservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class ChatRoomCreateRequest {
    // ai-service RefineRequest의 relation 제한과 같아야 한다(방의 relation이 그대로 전달된다)
    @NotBlank(message = "대상(relation)을 입력해주세요.")
    @Size(max = 30, message = "대상(relation)은 30자 이하여야 합니다.")
    @Pattern(regexp = "^[\\p{L}\\p{M}\\p{N} .,()·/&'_~-]+$", message = "대상(relation)에 사용할 수 없는 문자가 있습니다.")
    private String relation; // 프론트에서 넘겨줄 대상 ("부모님", "직장 상사" 등)
}
