package com.campusmate.attendance;

import com.campusmate.attendance.AttendanceDtos.CheckinEntry;
import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.RecentCheckin;
import com.campusmate.attendance.domain.AttendanceLedger;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.planner.Holiday;
import com.campusmate.planner.HolidayRepository;
import com.campusmate.timetable.TimetableSlotRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * One-tap marks after class: Went / Bunked / Cancelled. Marking the same class again changes the mark (never counts twice).
 * Called by the Today page and by the frontend when the student taps a confirm button in chat. The AI itself never calls this.
 */
@Service
public class CheckinService {

    private final AttendanceRecordRepository records;
    private final AttendanceBaselineRepository baselines;
    private final SubjectRepository subjects;
    private final TimetableSlotRepository timetable;
    private final HolidayRepository holidays;
    private final Clock clock;

    public CheckinService(AttendanceRecordRepository records, AttendanceBaselineRepository baselines,
                          SubjectRepository subjects, TimetableSlotRepository timetable,
                          HolidayRepository holidays, Clock clock) {
        this.records = records;
        this.baselines = baselines;
        this.subjects = subjects;
        this.timetable = timetable;
        this.holidays = holidays;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PendingCheckin> pending(long userId) {
        return pending(userId, baselines.findByUserId(userId), records.findByUserId(userId), names(userId));
    }

    /** Same as {@link #pending(long)} when the caller has already loaded baselines, records and subject names. */
    List<PendingCheckin> pending(long userId, List<AttendanceBaseline> base, List<AttendanceRecord> recs, Map<String, String> names) {
        List<AttendanceLedger.Slot> slots = timetable.findByUserIdOrderByWeekdayAscStartTimeAsc(userId).stream()
                .map(s -> new AttendanceLedger.Slot(s.getWeekday(), s.getStartTime(), s.getEndTime(), s.getSubjectCode()))
                .toList();
        Set<LocalDate> off = holidays.findByUserId(userId).stream().map(Holiday::getDay).collect(Collectors.toSet());
        LocalDate today = LocalDate.now(clock);
        LocalTime now = LocalTime.now(clock);
        return AttendanceLedger.pending(slots, off,
                        AttendanceService.toBaselines(base), AttendanceService.toMarks(recs), today, now).stream()
                .map(p -> new PendingCheckin(p.date(), p.start(), p.end(), p.subjectCode(), names.getOrDefault(p.subjectCode(), p.subjectCode())))
                .toList();
    }

    @Transactional
    public int mark(long userId, List<CheckinEntry> entries, RecordSource source) {
        Set<String> known = knownSubjects(userId);
        Map<String, LocalDate> baselineDates = baselines.findByUserId(userId).stream()
                .collect(Collectors.toMap(AttendanceBaseline::getSubjectCode, AttendanceBaseline::getAsOf, (a, b) -> a));
        LocalDate today = LocalDate.now(clock);
        int saved = 0;
        for (CheckinEntry e : entries) {
            String code = e.subjectCode().trim().toUpperCase(java.util.Locale.ROOT);
            if (!known.contains(code)) {
                throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "You don't have a subject with code " + code + ".");
            }
            if (e.date().isAfter(today)) {
                throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "You can only mark classes that already happened.");
            }
            LocalDate cut = baselineDates.get(code);
            if (cut != null && !e.date().isAfter(cut)) {
                throw new CampusMateException(ErrorCode.VALIDATION_FAILED,
                        "Classes up to " + cut + " are already in your imported totals for " + code + ".");
            }
            RecordStatus status = toRecord(e.status());
            Optional<AttendanceRecord> existing = records.findSlot(userId, e.date(), code, e.start());
            if (existing.isPresent()) {
                existing.get().mark(status, source);
            } else {
                records.save(new AttendanceRecord(userId, e.date(), code, e.start(), status, source));
            }
            saved++;
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<RecentCheckin> recent(long userId) {
        return records.findTop20ByUserIdAndSourceInOrderByClassDateDescSlotStartDesc(userId, List.of(RecordSource.CHECKIN, RecordSource.CHAT))
                .stream()
                .map(r -> new RecentCheckin(r.getId(), r.getClassDate(), r.getSlotStart(), r.getSubjectCode(), toCheckin(r.getStatus())))
                .toList();
    }

    @Transactional
    public void undo(long userId, long id) {
        AttendanceRecord r = records.findByIdAndUserId(id, userId)
                .filter(x -> x.getSource() == RecordSource.CHECKIN || x.getSource() == RecordSource.CHAT)
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "Check-in not found."));
        records.delete(r);
    }

    private Set<String> knownSubjects(long userId) {
        Set<String> codes = new HashSet<>();
        subjects.findByUserIdOrderByCode(userId).forEach(s -> codes.add(s.getCode()));
        baselines.findByUserId(userId).forEach(b -> codes.add(b.getSubjectCode()));
        return codes;
    }

    private Map<String, String> names(long userId) {
        return subjects.findByUserIdOrderByCode(userId).stream()
                .collect(Collectors.toMap(Subject::getCode, Subject::getName, (a, b) -> a));
    }

    static RecordStatus toRecord(CheckinStatus s) {
        return switch (s) {
            case WENT -> RecordStatus.PRESENT;
            case BUNKED -> RecordStatus.ABSENT;
            case CANCELLED -> RecordStatus.CANCELLED;
        };
    }

    static CheckinStatus toCheckin(RecordStatus s) {
        return switch (s) {
            case PRESENT -> CheckinStatus.WENT;
            case ABSENT, LEAVE -> CheckinStatus.BUNKED;
            case CANCELLED -> CheckinStatus.CANCELLED;
        };
    }
}
