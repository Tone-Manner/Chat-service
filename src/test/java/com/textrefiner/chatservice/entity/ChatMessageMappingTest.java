package com.textrefiner.chatservice.entity;

import com.textrefiner.chatservice.repository.ChatMessageRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** suggestions 컬럼 매핑을 실제 MySQL로 검증한다. 테스트 데이터는 롤백된다. */
@SpringBootTest(properties = "eureka.client.enabled=false")
@Transactional
class ChatMessageMappingTest {

    @Autowired
    private ChatMessageRepository repository;
    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("추천 문장은 저장 후 그대로 읽히고, 컬럼이 NULL인 예전 행은 빈 배열이다")
    void suggestionsMapping() {
        Long id = repository.save(new ChatMessage(-1L, "본문", List.of("문장 \"1\"", "문장2 😊"))).getId();
        entityManager.flush();
        entityManager.clear();

        assertThat(repository.findById(id).orElseThrow().getSuggestions())
                .containsExactly("문장 \"1\"", "문장2 😊");

        entityManager.createNativeQuery("update chat_message set suggestions = null where id = " + id)
                .executeUpdate();
        entityManager.clear();

        assertThat(repository.findById(id).orElseThrow().getSuggestions()).isEmpty();
    }
}
