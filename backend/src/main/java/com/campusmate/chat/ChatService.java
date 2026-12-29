package com.campusmate.chat;

import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.Turn;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Picks the engine: AI when a key is set and the call works, otherwise the rule-based Mate. Never fakes an AI reply. */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final Set<String> ATTENDANCE_TOOLS = Set.of("attendance_summary", "safe_to_skip", "what_if", "days_off", "semester_outlook");

    private final StudentTools tools;
    private final RuleBasedChatEngine rules;
    private final LlmChatEngine llm;
    private final int dailyPerStudent;
    private final Map<Long, Integer> asked = new ConcurrentHashMap<>();
    private volatile LocalDate day;

    public ChatService(StudentTools tools, RuleBasedChatEngine rules, LlmChatEngine llm,
                       @Value("${app.groq.daily-per-student:20}") int dailyPerStudent) {
        this.tools = tools;
        this.rules = rules;
        this.llm = llm;
        this.dailyPerStudent = dailyPerStudent;
    }

    public ChatReply chat(long userId, String message, List<Turn> history) {
        return withPendingNote(userId, answer(userId, message, history), Lang.of(message, history).english());
    }

    private ChatReply answer(long userId, String message, List<Turn> history) {
        if (llm.enabled() && mayAskAi(userId)) {
            try {
                return llm.reply(userId, message, history);
            } catch (RuntimeException e) {
                // Our own messages hold a reason or an HTTP status, never what the student wrote.
                log.warn("AI chat failed, using rules: {}", e instanceof AiUnavailable ? e.getMessage() : e.getClass().getSimpleName());
            }
        }
        return rules.reply(userId, message, history);
    }

    /** The free AI quota is shared by everyone, so one student cannot use it all. Kept in memory: a restart only resets the count. */
    private boolean mayAskAi(long userId) {
        LocalDate today = tools.today();
        if (!today.equals(day)) {
            asked.clear();
            day = today;
        }
        return asked.merge(userId, 1, Integer::sum) <= dailyPerStudent;
    }

    /** Unmarked classes make the percentages slightly old: said in a small line, and only under attendance answers. */
    private ChatReply withPendingNote(long userId, ChatReply r, boolean english) {
        if (r.toolsUsed().stream().noneMatch(ATTENDANCE_TOOLS::contains)) {
            return r;
        }
        int n = tools.pendingCheckins(userId).size();
        return n == 0 ? r : r.withNote(n + (n == 1 ? " class" : " classes") + (english ? " not marked yet, so this number may change a little." : " abhi mark nahi hui, isliye number thoda badal sakta hai."));
    }

    /** The AI could not give a usable answer. The message is safe to log. */
    static final class AiUnavailable extends RuntimeException {
        final int retryAfterSeconds;

        AiUnavailable(String reason) {
            this(reason, Integer.MAX_VALUE);
        }

        /** Busy, but free again after this many seconds. */
        AiUnavailable(String reason, int retryAfterSeconds) {
            super(reason);
            this.retryAfterSeconds = retryAfterSeconds;
        }
    }
}
