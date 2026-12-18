package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.domain.AttendanceStatus;

/** Mate's tone, decided by Java's numbers, never by the AI. */
public enum Mood {
    CHILL, CAREFUL, NUDGE, MOTIVATE, HONEST, NEUTRAL;

    public static Mood of(SubjectAttendance s) {
        if (s.status() == AttendanceStatus.NO_CLASSES) {
            return NEUTRAL;
        }
        if (s.status() == AttendanceStatus.DANGER) {
            return s.reachable() ? MOTIVATE : HONEST;
        }
        if (s.canSkip() >= 2) {
            return CHILL;
        }
        return s.canSkip() == 1 ? CAREFUL : NUDGE;
    }

    public String wire() {
        return name().toLowerCase();
    }
}
