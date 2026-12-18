package com.campusmate.attendance;

import com.campusmate.attendance.domain.AttendanceFigures;
import com.campusmate.attendance.domain.AttendanceStatus;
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

    public record SubjectAttendance(String subjectCode, String subjectName, int attended, int total, Double percent,
                                    AttendanceStatus status, int canSkip, int mustAttend, boolean reachable) {
        static SubjectAttendance of(String code, String name, AttendanceFigures f) {
            return new SubjectAttendance(code, name, f.attended(), f.total(), f.percent(), f.status(),
                    f.canSkip(), f.mustAttend(), f.reachable());
        }
    }

    public record Overall(int attended, int total, Double percent, AttendanceStatus status) {
    }

    public record AttendanceSummary(LocalDate asOf, int pendingCount, int thresholdPercent, Overall overall,
                                    List<SubjectAttendance> subjects) {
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
