package com.textrefiner.chatservice.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StringListJsonConverterTest {

    private final StringListJsonConverter converter = new StringListJsonConverter();

    @Test
    @DisplayName("따옴표, 줄바꿈, 이모지가 있는 문장도 그대로 복원된다")
    void roundTrip() {
        List<String> values = List.of("그는 \"내일\"이라 했어", "두 줄\n문장", "좋아요 😊");

        assertThat(converter.convertToEntityAttribute(converter.convertToDatabaseColumn(values)))
                .isEqualTo(values);
    }

    @Test
    @DisplayName("빈 목록은 NULL로 저장하고, NULL인 예전 행은 빈 목록으로 읽는다")
    void emptyAndLegacy() {
        assertThat(converter.convertToDatabaseColumn(List.of())).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
    }
}
