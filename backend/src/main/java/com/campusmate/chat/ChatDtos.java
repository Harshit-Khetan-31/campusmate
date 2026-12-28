package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.CheckinEntry;
import com.campusmate.attendance.AttendanceDtos.Figures;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    /** history: the last few messages of the open chat, oldest first. Context only, never proof for a number. */
    public record ChatRequest(@NotBlank @Size(max = 500) String message, @Size(max = 8) List<@NotNull @Valid Turn> history) {
        List<Turn> turns() {
            return history == null ? List.of() : history;
        }
    }

    public record Turn(@NotNull @Pattern(regexp = "me|mate") String role, @NotNull @Size(max = 1000) String text) {
        boolean fromStudent() {
            return "me".equals(role);
        }
    }

    /**
     * A confirm button; nothing is saved until the student taps it. CHECKIN: the frontend sends {@code entry} to POST /checkin.
     * TOTALS: it sends {@code totals} to POST /attendance/totals.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Action(String label, String type, CheckinEntry entry, Totals totals) {
        static Action checkin(String label, CheckinEntry entry) {
            return new Action(label, "CHECKIN", entry, null);
        }

        static Action totals(String label, Totals totals) {
            return new Action(label, "TOTALS", null, totals);
        }
    }

    /** was = the figures the student saw, null without attendance so far. */
    public record Totals(String subjectCode, String subjectName, int attended, int total, boolean adjust, Figures was) {
    }

    public record ChatReply(String reply, String mode, String mood, List<String> toolsUsed,
                            List<String> suggestions, List<Action> actions, String note) {
        ChatReply withNote(String n) {
            return new ChatReply(reply, mode, mood, toolsUsed, suggestions, actions, n);
        }
    }

    public record Brief(String greeting, String verdict, String mood, List<String> chips) {
    }
}
