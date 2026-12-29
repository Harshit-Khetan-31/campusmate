package com.campusmate.attendance;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.domain.AttendanceLedger.Baseline;
import com.campusmate.attendance.domain.AttendanceLedger.Mark;
import com.campusmate.attendance.domain.AttendanceMath;
import com.campusmate.attendance.domain.ClassCalendar;
import com.campusmate.attendance.domain.ClassCalendar.Held;
import com.campusmate.attendance.domain.ClassCalendar.Session;
import com.campusmate.attendance.domain.SemesterMath;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.user.UserService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Counts classes between dates, looks ahead to the last working day, and turns a portal percentage into class counts. */
@Service
public class SemesterService {

    static final int MAX_DAYS = 366;

    /** from = null: no start date was given and there are no stored totals to count on from. noTimetable: this subject is not in the timetable, so its classes cannot be counted. */
    public record SubjectCount(String subjectCode, String subjectName, LocalDate from, int classes, int cancelled, boolean noTimetable) {
    }

    /** to = the last day really counted (the last working day can cut it short). */
    public record ClassCount(LocalDate from, LocalDate to, List<SubjectCount> subjects, List<LocalDate> holidays, LocalDate lastWorkingDay) {
    }

    /** What is still possible for one subject. mustAttend / canMiss are of the classes left, to finish at goalPercent. */
    public record SubjectOutlook(String subjectCode, String subjectName, int attended, int total, Double percent, int left, Double bestPercent,
                                 int goalPercent, int mustAttend, int canMiss, boolean reachable, boolean noTimetable) {
    }

    /** until is null when the last working day is not known and no date was given; then there are no subjects either. */
    public record Outlook(LocalDate until, LocalDate lastWorkingDay, List<SubjectOutlook> subjects) {
    }

    public enum FitStatus { OK, NO_TOTALS, NO_TIMETABLE, NOTHING_FITS }

    public record FitOption(int attended, int total, Double percent, int extra) {
    }

    /** countedTotal = classes held up to {@code until}: the stored total plus or minus {@code classesAdded} from the timetable. */
    public record PercentFit(FitStatus status, String subjectCode, String subjectName, LocalDate countedFrom, LocalDate until,
                             int classesAdded, int countedTotal, List<FitOption> options) {
    }

    private final CalendarService calendars;
    private final AttendanceService attendance;
    private final SubjectRepository subjects;
    private final UserService users;
    private final Clock clock;

    public SemesterService(CalendarService calendars, AttendanceService attendance, SubjectRepository subjects, UserService users, Clock clock) {
        this.calendars = calendars;
        this.attendance = attendance;
        this.subjects = subjects;
        this.users = users;
        this.clock = clock;
    }

    /**
     * Classes from one day to another, both included. subjectCode null = every subject in the timetable.
     * from null = from the day after the subject's stored totals, i.e. the classes they do not hold yet.
     */
    @Transactional(readOnly = true)
    public ClassCount count(long userId, String subjectCode, LocalDate from, LocalDate to) {
        LocalDate first = from == null ? LocalDate.now(clock).minusDays(MAX_DAYS / 2) : from;
        if (to.isBefore(first) || to.isAfter(first.plusDays(MAX_DAYS))) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Pick a start and an end date at most a year apart.");
        }
        ClassCalendar calendar = withTimetable(userId);
        LocalDate end = calendar.over(to) ? calendar.lastWorkingDay() : to;
        List<Mark> marks = attendance.marks(userId);
        List<SubjectCount> list = mine(userId, subjectCode).stream()
                .filter(s -> subjectCode != null || calendar.hasClasses(s.getCode()))
                .map(s -> {
                    Baseline base = from == null ? attendance.stored(userId, s.getCode()) : null;
                    LocalDate start = from != null ? from : base == null ? null : base.asOf().plusDays(1);
                    Held h = start == null || start.isAfter(end) ? new Held(0, 0) : calendar.held(s.getCode(), start, end, marks);
                    return new SubjectCount(s.getCode(), s.getName(), start, h.classes(), h.cancelled(), !calendar.hasClasses(s.getCode()));
                }).toList();
        LocalDate earliest = list.stream().map(SubjectCount::from).filter(java.util.Objects::nonNull).min(java.util.Comparator.naturalOrder()).orElse(end);
        List<LocalDate> off = calendar.holidays().stream()
                .filter(d -> !d.isBefore(earliest) && !d.isAfter(end) && calendar.week().containsKey(d.getDayOfWeek())).sorted().toList();
        return new ClassCount(from, end, list, off, calendar.lastWorkingDay());
    }

    /** From now to {@code until} (default: the last working day). Classes already inside the totals or already marked are not "left". */
    @Transactional(readOnly = true)
    public Outlook outlook(long userId, String subjectCode, LocalDate until) {
        ClassCalendar calendar = withTimetable(userId);
        LocalDate end = until == null ? calendar.lastWorkingDay() : calendar.over(until) ? calendar.lastWorkingDay() : until;
        LocalDate today = LocalDate.now(clock);
        if (end == null) {
            return new Outlook(null, null, List.of());
        }
        if (end.isAfter(today.plusDays(MAX_DAYS))) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Pick a date at most a year from today.");
        }
        AttendanceSummary summary = attendance.summary(userId);
        int goal = summary.clearPercent() == null ? summary.thresholdPercent() : summary.clearPercent();
        List<Mark> marks = attendance.marks(userId);
        List<SubjectOutlook> list = mine(userId, subjectCode).stream()
                .filter(s -> subjectCode != null || calendar.hasClasses(s.getCode()))
                .map(s -> {
                    SubjectAttendance now = summary.subjects().stream().filter(x -> x.subjectCode().equals(s.getCode())).findFirst().orElse(null);
                    int a = now == null ? 0 : now.attended(), t = now == null ? 0 : now.total();
                    int left = left(calendar, attendance.stored(userId, s.getCode()), marks, s.getCode(), today, end);
                    SemesterMath.Outlook o = SemesterMath.outlook(a, t, left, goal);
                    int used = goal;
                    if (!o.reachable() && goal != summary.thresholdPercent()) { // 85% is gone: say what the rule itself still needs
                        SemesterMath.Outlook rule = SemesterMath.outlook(a, t, left, summary.thresholdPercent());
                        if (rule.reachable()) {
                            o = rule;
                            used = summary.thresholdPercent();
                        }
                    }
                    return new SubjectOutlook(s.getCode(), s.getName(), a, t, AttendanceMath.percent(a, t), left,
                            AttendanceMath.percent(o.bestAttended(), o.bestTotal()), used, o.mustAttend(), o.canMiss(), o.reachable(), !calendar.hasClasses(s.getCode()));
                }).toList();
        return new Outlook(end, calendar.lastWorkingDay(), list);
    }

    private int left(ClassCalendar calendar, Baseline stored, List<Mark> marks, String code, LocalDate today, LocalDate end) {
        LocalTime now = LocalTime.now(clock);
        int left = 0;
        for (LocalDate d = today; !d.isAfter(end); d = d.plusDays(1)) {
            LocalDate day = d;
            if (stored != null && !d.isAfter(stored.asOf())) {
                continue; // already inside the totals
            }
            for (Session s : calendar.on(d)) {
                boolean marked = marks.stream().anyMatch(m -> m.subjectCode().equals(code) && m.date().equals(day) && (m.start() == null || m.start().equals(s.start())));
                if (s.subjectCode().equals(code) && !marked && (d.isAfter(today) || s.end().isAfter(now))) {
                    left += s.countsAs();
                }
            }
        }
        return left;
    }

    /** "The portal says 87% till 30 Dec": the total comes from the timetable, the attended count is the one that shows as 87%. */
    @Transactional(readOnly = true)
    public PercentFit fitPercent(long userId, String subjectCode, BigDecimal percent, LocalDate upTo) {
        String code = attendance.existing(userId, subjectCode);
        String name = subjects.findByUserIdAndCode(userId, code).map(Subject::getName).orElse(code);
        LocalDate today = LocalDate.now(clock);
        ClassCalendar calendar = calendars.of(userId);
        LocalDate until = upTo == null || upTo.isAfter(today) ? today : upTo;
        until = calendar.over(until) ? calendar.lastWorkingDay() : until;
        Baseline base = attendance.stored(userId, code);
        if (base == null || base.total() == 0) {
            return new PercentFit(FitStatus.NO_TOTALS, code, name, null, until, 0, 0, List.of());
        }
        if (!calendar.hasClasses(code) && !until.equals(base.asOf())) {
            return new PercentFit(FitStatus.NO_TIMETABLE, code, name, base.asOf(), until, 0, base.total(), List.of());
        }
        List<Mark> marks = attendance.marks(userId);
        int added = until.isBefore(base.asOf()) ? -calendar.held(code, until.plusDays(1), base.asOf(), marks).classes()
                : calendar.held(code, base.asOf().plusDays(1), until, marks).classes();
        int total = base.total() + added;
        List<FitOption> options = SemesterMath.fits(percent, total).stream()
                .map(f -> new FitOption(f.attended(), f.total(), AttendanceMath.percent(f.attended(), f.total()), f.extra())).toList();
        return new PercentFit(options.isEmpty() ? FitStatus.NOTHING_FITS : FitStatus.OK, code, name, base.asOf(), until, added, total, options);
    }

    @Transactional(readOnly = true)
    public LocalDate lastWorkingDay(long userId) {
        return users.get(userId).getLastWorkingDay();
    }

    /** What one lab session counts as now, or null when the subject has no lab in the timetable. */
    @Transactional(readOnly = true)
    public Integer labCount(long userId, String subjectCode) {
        String code = attendance.existing(userId, subjectCode);
        return hasLab(userId, code) ? subjects.findByUserIdAndCode(userId, code).map(Subject::getLabCountsAs).orElse(null) : null;
    }

    @Transactional
    public AttendanceSummary setLabCount(long userId, String subjectCode, int countsAs) {
        Subject s = subjects.findByUserIdAndCode(userId, subjectCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "No subject " + subjectCode + "."));
        if (!hasLab(userId, s.getCode())) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, s.getName() + " has no lab in your timetable.");
        }
        s.setLabCountsAs(countsAs);
        subjects.flush();
        return attendance.summary(userId);
    }

    private boolean hasLab(long userId, String code) {
        return calendars.of(userId).hasLab(code);
    }

    private ClassCalendar withTimetable(long userId) {
        ClassCalendar c = calendars.of(userId);
        if (c.week().isEmpty()) {
            throw new CampusMateException(ErrorCode.NO_DATA, "Add your timetable first, then I can count classes.");
        }
        return c;
    }

    private List<Subject> mine(long userId, String subjectCode) {
        if (subjectCode == null) {
            return subjects.findByUserIdOrderByCode(userId);
        }
        return List.of(subjects.findByUserIdAndCode(userId, subjectCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "No subject " + subjectCode + ".")));
    }
}
