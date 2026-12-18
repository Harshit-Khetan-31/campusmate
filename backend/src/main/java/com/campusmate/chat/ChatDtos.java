package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.CheckinEntry;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record ChatRequest(@NotBlank @Size(max = 500) String message) {
    }

    /** A confirm button. The frontend calls POST /checkin with {@code entry} only when the student taps it. */
    public record Action(String label, String type, CheckinEntry entry) {
        static Action checkin(String label, CheckinEntry entry) {
            return new Action(label, "CHECKIN", entry);
        }
    }

    public record ChatReply(String reply, String mode, String mood, List<String> toolsUsed,
                            List<String> suggestions, List<Action> actions) {
    }

    public record Brief(String greeting, String verdict, String mood, List<String> chips) {
    }
}
