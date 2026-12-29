package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.CheckinEntry;
import com.campusmate.attendance.AttendanceDtos.Figures;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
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
     * TOTALS: it sends {@code totals} to POST /attendance/totals. LAST_DAY and LAB_COUNT: the two settings that change how classes are counted.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Action(String label, String type, CheckinEntry entry, Totals totals, LastDay lastDay, LabCount labCount) {
        static Action checkin(String label, CheckinEntry entry) {
            return new Action(label, "CHECKIN", entry, null, null, null);
        }

        static Action totals(String label, Totals totals) {
            return new Action(label, "TOTALS", null, totals, null, null);
        }

        static Action lastDay(String label, LastDay day) {
            return new Action(label, "LAST_DAY", null, null, day, null);
        }

        static Action labCount(String label, LabCount lab) {
            return new Action(label, "LAB_COUNT", null, null, null, lab);
        }
    }

    /** was = the figures the student saw, null without attendance so far. */
    public record Totals(String subjectCode, String subjectName, int attended, int total, boolean adjust, LocalDate asOf, Figures was) {
    }

    /** The last day with classes this semester. was = the day stored before, null when there was none. */
    public record LastDay(LocalDate date, LocalDate was) {
    }

    public record LabCount(String subjectCode, String subjectName, int countsAs, int was) {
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
