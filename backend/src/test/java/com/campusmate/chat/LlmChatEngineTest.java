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

    @Test
    void numbersMustMatchWholeTokens() {
        String tools = "{\"percent\":77.5,\"attended\":31}";
        // 7 only appears inside 77.5 and 3 only inside 31: neither counts as evidence.
        assertThatThrownBy(() -> LlmChatEngine.checkNumbers("You can skip 7 classes.", tools))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> LlmChatEngine.checkNumbers("You attended 3.", tools))
                .isInstanceOf(IllegalStateException.class);
        LlmChatEngine.checkNumbers("You attended 31 and sit at 77.5.", tools);
    }
}
