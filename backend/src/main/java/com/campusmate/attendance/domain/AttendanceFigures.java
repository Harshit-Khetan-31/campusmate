package com.campusmate.attendance.domain;

/**
 * Everything the app says about one subject, computed by {@link AttendanceMath}.
 *
 * @param percent    one decimal, display only (null when no classes); never used in decisions
 * @param canSkip    classes that can still be missed now while staying at the rule
 * @param mustAttend classes in a row needed to get back to the rule (0 when already there)
 * @param reachable  false only when the rule cannot be reached by attending (rule 100% and a class already missed)
 */
public record AttendanceFigures(
        int attended,
        int total,
        Double percent,
        AttendanceStatus status,
        int canSkip,
        int mustAttend,
        boolean reachable) {
}
