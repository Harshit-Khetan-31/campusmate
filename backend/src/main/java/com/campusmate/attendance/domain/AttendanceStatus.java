package com.campusmate.attendance.domain;

/** Status shown as TEXT next to every attendance number (never colour alone). */
public enum AttendanceStatus {
    /** At least 5 points above the rule: room to breathe. */
    SAFE,
    /** At or above the rule, but by less than 5 points. */
    WARNING,
    /** Below the rule. */
    DANGER,
    /** No classes held yet. */
    NO_CLASSES
}
