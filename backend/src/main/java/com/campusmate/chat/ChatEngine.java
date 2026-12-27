package com.campusmate.chat;

import com.campusmate.chat.ChatDtos.ChatReply;
import com.campusmate.chat.ChatDtos.Turn;
import java.util.List;

/** Turns a student's message into a reply using only {@link StudentTools}. Two implementations: rules and AI. */
public interface ChatEngine {

    ChatReply reply(long userId, String message, List<Turn> history);

    /** "ai" or "rules", sent to the frontend so the UI can show which one answered. */
    String mode();
}
