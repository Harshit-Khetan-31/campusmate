package com.campusmate.chat;

import com.campusmate.chat.ChatDtos.ChatReply;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Picks the engine: AI when a key is set and the call works, otherwise the rule-based Mate. Never fakes an AI reply. */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final RuleBasedChatEngine rules;
    private final Optional<LlmChatEngine> llm;

    public ChatService(RuleBasedChatEngine rules, Optional<LlmChatEngine> llm) {
        this.rules = rules;
        this.llm = llm;
    }

    public ChatReply chat(long userId, String message) {
        if (llm.isPresent() && llm.get().enabled()) {
            try {
                return llm.get().reply(userId, message);
            } catch (RuntimeException e) {
                log.warn("AI chat failed, using rules: {}", e.getClass().getSimpleName());
            }
        }
        return rules.reply(userId, message);
    }
}
