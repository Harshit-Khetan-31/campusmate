package com.campusmate.attendance;

import com.campusmate.attendance.domain.AttendanceFigures;
import com.campusmate.attendance.domain.AttendanceStatus;
import com.campusmate.attendance.domain.AttendanceZone;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Request and response shapes for attendance and check-ins (contracts/API.md). */
public final class AttendanceDtos {

    private AttendanceDtos() {
    }

    /**
     * One tracked subject. status / canSkip / mustAttend are against the student's rule (e.g. 75%).
     * When the student's college has a condonation band, zone / canSkipClear / mustAttendClear say where they stand against
     * the clear percent (e.g. 85%) and are null otherwise. courseCode / part are set for the parts of an integrated course.
     */
    public record SubjectAttendance(String subjectCode, String subjectName, int attended, int total, Double percent,
                                    AttendanceStatus status, int canSkip, int mustAttend, boolean reachable,
                                    AttendanceZone zone, Integer canSkipClear, Integer mustAttendClear, boolean clearReachable,
                                    String courseCode, String part) {
        /** Without the college bands or course parts (kept so plain subjects are easy to build). */
        public SubjectAttendance(String subjectCode, String subjectName, int attended, int total, Double percent,
                                 AttendanceStatus status, int canSkip, int mustAttend, boolean reachable) {
            this(subjectCode, subjectName, attended, total, percent, status, canSkip, mustAttend, reachable,
                    null, null, null, true, null, null);
        }

        static SubjectAttendance of(String code, String name, AttendanceFigures f) {
            return new SubjectAttendance(code, name, f.attended(), f.total(), f.percent(), f.status(),
                    f.canSkip(), f.mustAttend(), f.reachable());
        }
    }

    /** One of the student's subjects, wherever it came from (timetable, attendance or a subjects file). */
    public record SubjectInfo(String code, String name, int credits, String part, String componentOf,
                              boolean hasAttendance, boolean inTimetable) {
    }

    public record RenameRequest(@NotBlank @Size(max = 120) String name, @Min(0) @Max(40) Integer credits) {
    }

    public record CoursePart(String subjectCode, String subjectName, String part, Double percent, AttendanceStatus status,
                             AttendanceZone zone) {
    }

    /** An integrated course: it is only as good as its weakest part, because each part must meet the rule on its own. */
    public record IntegratedCourse(String courseCode, String courseName, AttendanceStatus status, AttendanceZone zone,
                                   String weakestPart, List<CoursePart> parts) {
    }

    public record ComponentRequest(@Size(max = 20) String componentOf,
                                   @Pattern(regexp = "^(THEORY|LAB)?$", message = "THEORY or LAB") String part) {
    }

    public record Overall(int attended, int total, Double percent, AttendanceStatus status) {
    }

    /** clearPercent is null when the student has no condonation band; integrated lists courses made of several parts. */
    public record AttendanceSummary(LocalDate asOf, int pendingCount, int thresholdPercent, Integer clearPercent, Overall overall,
                                    List<SubjectAttendance> subjects, List<IntegratedCourse> integrated) {
        public AttendanceSummary(LocalDate asOf, int pendingCount, int thresholdPercent, Overall overall,
                                 List<SubjectAttendance> subjects) {
            this(asOf, pendingCount, thresholdPercent, null, overall, subjects, List.of());
        }
    }

    /** Attended out of total, e.g. 43/49. */
    public record Figures(@Min(0) @Max(10000) int attended, @Min(0) @Max(10000) int total) {
    }

    public record TotalsRequest(@NotBlank @Size(max = 20) String subjectCode, @Min(0) @Max(10000) int attended,
                                @Min(1) @Max(10000) int total, boolean adjust, LocalDate asOf, @Valid Figures was) {
    }

    /** The stored totals before a change, kept by the frontend for Undo. */
    public record StoredTotals(@Min(0) @Max(10000) int attended, @Min(0) @Max(10000) int total, @NotNull LocalDate asOf) {
    }

    public record TotalsResult(AttendanceSummary summary, StoredTotals previous, Figures saved) {
    }

    public record UndoTotalsRequest(@NotBlank @Size(max = 20) String subjectCode, @NotNull @Valid Figures saved, @Valid StoredTotals previous) {
    }

    public record LabRequest(@Min(1) @Max(4) int countsAs) {
    }

    /** What an update would do; nothing is saved. board = the live figures afterwards, with classes marked after that day. before = null without attendance so far, after = null when the figures are impossible. */
    public record TotalsPreview(SubjectAttendance before, int attended, int total, SubjectAttendance after, boolean upToToday, Figures board) {
        public TotalsPreview(SubjectAttendance before, int attended, int total, SubjectAttendance after, boolean upToToday) {
            this(before, attended, total, after, upToToday, new Figures(attended, total));
        }
    }

    public record WhatIfRequest(@NotBlank String subjectCode, @Min(0) @Max(200) int attendNext, @Min(0) @Max(200) int missNext) {
    }

    public record WhatIfResult(SubjectAttendance before, SubjectAttendance after) {
    }

    public record PendingCheckin(LocalDate date, LocalTime start, LocalTime end, String subjectCode, String subjectName) {
    }

    public enum CheckinStatus { WENT, BUNKED, CANCELLED }

    public record CheckinEntry(@NotNull LocalDate date, LocalTime start, @NotBlank @Size(max = 20) String subjectCode,
                               @NotNull CheckinStatus status) {
    }

    public record CheckinRequest(@NotEmpty @Size(max = 50) List<@Valid CheckinEntry> entries) {
    }

    public record CheckinResult(int saved, AttendanceSummary summary) {
    }

    public record RecentCheckin(Long id, LocalDate date, LocalTime start, String subjectCode, CheckinStatus status) {
    }

    public record QuickSubject(@Size(max = 20) @Pattern(regexp = "^[A-Za-z0-9_-]*$", message = "letters, digits, - or _ only") String code,
                               @NotBlank @Size(max = 120) String name,
                               @Min(0) @Max(10000) int attended, @Min(0) @Max(10000) int total) {
    }

    public record QuickRequest(@NotEmpty @Size(max = 20) List<@Valid QuickSubject> subjects) {
    }
}
