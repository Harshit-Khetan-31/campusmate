package com.campusmate.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LlmChatEngineTest {

    @Test
    void stripsEmojis() {
        assertThat(LlmChatEngine.clean("DBMS is fine \uD83D\uDE0E go chill \u2705")).isEqualTo("DBMS is fine go chill");
    }

    @Test
    void rejectsNumbersThatAreNotInToolResults() {
        String tools = "{\"subjectCode\":\"CS301\",\"attended\":31,\"total\":40,\"percent\":77.5,\"canSkip\":1}";
        LlmChatEngine.checkNumbers("DBMS is at 77.5% with 1 bunk left.", tools);
        assertThatThrownBy(() -> LlmChatEngine.checkNumbers("DBMS is at 80% so bunk 3.", tools))
                .isInstanceOf(IllegalStateException.class);
    }
}
