package com.campusmate.attendance;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.CheckinRequest;
import com.campusmate.attendance.AttendanceDtos.ComponentRequest;
import com.campusmate.attendance.AttendanceDtos.CheckinResult;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.QuickRequest;
import com.campusmate.attendance.AttendanceDtos.RenameRequest;
import com.campusmate.attendance.AttendanceDtos.SubjectInfo;
import com.campusmate.attendance.AttendanceDtos.RecentCheckin;
import com.campusmate.attendance.AttendanceDtos.WhatIfRequest;
import com.campusmate.attendance.AttendanceDtos.WhatIfResult;
import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import com.campusmate.importer.ImportService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AttendanceController {

    private final AttendanceService attendance;
    private final CheckinService checkins;
    private final ImportService imports;
    private final SemesterService semester;

    public AttendanceController(AttendanceService attendance, CheckinService checkins, ImportService imports, SemesterService semester) {
        this.attendance = attendance;
        this.checkins = checkins;
        this.imports = imports;
        this.semester = semester;
    }

    @GetMapping("/attendance/summary")
    public ApiResponse<AttendanceSummary> summary() {
        return ApiResponse.ok(attendance.summary(CurrentUser.id()));
    }

    @PostMapping("/attendance/what-if")
    public ApiResponse<WhatIfResult> whatIf(@Valid @RequestBody WhatIfRequest r) {
        return ApiResponse.ok(attendance.whatIf(CurrentUser.id(), r.subjectCode(), r.attendNext(), r.missNext()));
    }

    @GetMapping("/subjects")
    public ApiResponse<List<SubjectInfo>> subjects() {
        return ApiResponse.ok(attendance.subjectList(CurrentUser.id()));
    }

    @PatchMapping("/subjects/{code}")
    public ApiResponse<List<SubjectInfo>> rename(@PathVariable String code, @Valid @RequestBody RenameRequest r) {
        return ApiResponse.ok(attendance.renameSubject(CurrentUser.id(), code, r.name(), r.credits()));
    }

    /** Links a subject as the theory/lab part of another subject (integrated course), or unlinks it. */
    @PatchMapping("/subjects/{code}/component")
    public ApiResponse<AttendanceSummary> component(@PathVariable String code, @Valid @RequestBody ComponentRequest r) {
        return ApiResponse.ok(attendance.setComponent(CurrentUser.id(), code, r.componentOf(), r.part()));
    }

    /** How many attendances one lab session of this subject counts as. */
    @PatchMapping("/subjects/{code}/lab")
    public ApiResponse<AttendanceSummary> lab(@PathVariable String code, @Valid @RequestBody AttendanceDtos.LabRequest r) {
        return ApiResponse.ok(semester.setLabCount(CurrentUser.id(), code, r.countsAs()));
    }

    @PostMapping("/attendance/quick")
    public ApiResponse<AttendanceSummary> quick(@Valid @RequestBody QuickRequest r) {
        long id = CurrentUser.id();
        imports.quickAdd(id, r.subjects().stream()
                .map(s -> new ImportService.QuickEntry(s.code(), s.name(), s.attended(), s.total())).toList());
        return ApiResponse.ok(attendance.summary(id));
    }

    /** New totals for one subject, after the student confirmed them (Mate's Update button). */
    @PostMapping("/attendance/totals")
    public ApiResponse<AttendanceDtos.TotalsResult> totals(@Valid @RequestBody AttendanceDtos.TotalsRequest r) {
        return ApiResponse.ok(attendance.setTotals(CurrentUser.id(), r));
    }

    @PostMapping("/attendance/totals/undo")
    public ApiResponse<AttendanceSummary> undoTotals(@Valid @RequestBody AttendanceDtos.UndoTotalsRequest r) {
        return ApiResponse.ok(attendance.undoTotals(CurrentUser.id(), r));
    }

    @GetMapping("/checkin/pending")
    public ApiResponse<List<PendingCheckin>> pending() {
        return ApiResponse.ok(checkins.pending(CurrentUser.id()));
    }

    @PostMapping("/checkin")
    public ApiResponse<CheckinResult> checkin(@Valid @RequestBody CheckinRequest r) {
        long id = CurrentUser.id();
        int saved = checkins.mark(id, r.entries(), RecordSource.CHECKIN);
        return ApiResponse.ok(new CheckinResult(saved, attendance.summary(id)));
    }

    @GetMapping("/checkin/recent")
    public ApiResponse<List<RecentCheckin>> recent() {
        return ApiResponse.ok(checkins.recent(CurrentUser.id()));
    }

    @DeleteMapping("/checkin/{id}")
    public ApiResponse<AttendanceSummary> undo(@PathVariable long id) {
        long user = CurrentUser.id();
        checkins.undo(user, id);
        return ApiResponse.ok(attendance.summary(user));
    }
}
