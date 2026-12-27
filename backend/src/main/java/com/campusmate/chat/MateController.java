package com.campusmate.chat;

import com.campusmate.auth.CurrentUser;
import com.campusmate.chat.ChatDtos.Brief;
import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.ChatRequest;
import com.campusmate.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MateController {

    private final ChatService chat;
    private final RuleBasedChatEngine rules;

    public MateController(ChatService chat, RuleBasedChatEngine rules) {
        this.chat = chat;
        this.rules = rules;
    }

    @GetMapping("/mate/brief")
    public ApiResponse<Brief> brief() {
        return ApiResponse.ok(rules.brief(CurrentUser.id()));
    }

    @PostMapping("/chat")
    public ApiResponse<ChatReply> chat(@Valid @RequestBody ChatRequest r) {
        return ApiResponse.ok(chat.chat(CurrentUser.id(), r.message(), r.turns()));
    }
}
