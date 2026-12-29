package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.CheckinStatus;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.SubjectInfo;
import com.campusmate.attendance.AttendanceDtos.TotalsPreview;
import com.campusmate.attendance.AttendanceDtos.WhatIfResult;
import com.campusmate.attendance.AttendanceService;
import com.campusmate.attendance.CheckinService;
import com.campusmate.attendance.SemesterService;
import com.campusmate.attendance.domain.TotalsUpdate;
import com.campusmate.deadline.DeadlineService;
import com.campusmate.deadline.DeadlineService.DeadlineDto;
import com.campusmate.exam.ExamService;
import com.campusmate.exam.ExamService.ExamDto;
import com.campusmate.gpa.GpaService;
import com.campusmate.gpa.MarksService;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import com.campusmate.planner.Holiday;
import com.campusmate.planner.HolidayRepository;
import com.campusmate.planner.PlannerService;
import com.campusmate.planner.domain.SkipPlanner.PlannerResult;
import com.campusmate.timetable.TimetableService;
import com.campusmate.user.UserService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The ONLY things Mate (rules or AI) can call (contracts/API.md, "Chat tools"). Each runs for the given signed-in user,
 * whose id comes from the JWT in the controller, never from the AI. None of them writes data.
 */
@Component
public class StudentTools {

    private final AttendanceService attendance;
    private final CheckinService checkins;
    private final PlannerService planner;
    private final TimetableService timetable;
    private final DeadlineService deadlines;
    private final ExamService exams;
    private final GpaService gpa;
    private final MarksService marks;
    private final UserService users;
    private final SemesterService semester;
    private final HolidayRepository holidayRepository;
    private final Clock clock;

    public StudentTools(AttendanceService attendance, CheckinService checkins, PlannerService planner,
                        TimetableService timetable, DeadlineService deadlines, ExamService exams, GpaService gpa,
                        MarksService marks, UserService users, SemesterService semester,
                        HolidayRepository holidayRepository, Clock clock) {
        this.attendance = attendance;
        this.checkins = checkins;
        this.planner = planner;
        this.timetable = timetable;
        this.deadlines = deadlines;
        this.exams = exams;
        this.gpa = gpa;
        this.marks = marks;
        this.users = users;
        this.semester = semester;
        this.holidayRepository = holidayRepository;
        this.clock = clock;
    }

    public AttendanceSummary attendanceSummary(long userId) { return attendance.summary(userId); }

    public SubjectAttendance safeToSkip(long userId, String subjectCode) { return attendance.subject(userId, subjectCode); }

    public WhatIfResult whatIf(long userId, String subjectCode, int attendNext, int missNext) {
        return attendance.whatIf(userId, subjectCode, attendNext, missNext);
    }

    /** Old and new figures for totals the student typed. Saves nothing. */
    public TotalsPreview previewTotals(long userId, String subjectCode, TotalsUpdate update, LocalDate upTo) {
        return attendance.previewTotals(userId, subjectCode, update, upTo);
    }

    public SemesterService.ClassCount countClasses(long userId, String subjectCode, LocalDate from, LocalDate to) {
        return semester.count(userId, subjectCode, from, to);
    }

    public SemesterService.Outlook outlook(long userId, String subjectCode, LocalDate until) { return semester.outlook(userId, subjectCode, until); }

    /** Class counts a portal percentage can stand for. Saves nothing. */
    public SemesterService.PercentFit fitPercent(long userId, String subjectCode, BigDecimal percent, LocalDate upTo) {
        return semester.fitPercent(userId, subjectCode, percent, upTo);
    }

    public LocalDate lastWorkingDay(long userId) { return semester.lastWorkingDay(userId); }

    public Integer labCount(long userId, String subjectCode) { return semester.labCount(userId, subjectCode); }

    public PlannerResult daysOff(long userId, LocalDate from, LocalDate to) { return planner.daysOff(userId, from, to); }

    public TimetableService.Today todayClasses(long userId) { return timetable.today(userId); }

    public TimetableService.Week weekTimetable(long userId) { return timetable.week(userId); }

    public List<DeadlineDto> deadlines(long userId, int days) { return deadlines.list(userId, days); }

    public List<ExamDto> upcomingExams(long userId) { return exams.upcoming(userId); }

    public GpaService.GpaDto gpa(long userId) { return gpa.gpa(userId); }

    public TargetResult gpaTarget(long userId, BigDecimal targetCgpa, int nextSemCredits) {
        return gpa.target(userId, targetCgpa, nextSemCredits);
    }

    /** The rest of the degree for a target CGPA. Needs only the results (grades), no internal marks. */
    public GpaService.DegreeDto degreePlan(long userId, BigDecimal targetCgpa) { return gpa.degreePlan(userId, targetCgpa); }

    /** SEE marks needed in one subject (current semester) for a grade. */
    public MarksService.NeededDto marksNeeded(long userId, String subjectCode, String grade) {
        return marks.needed(userId, null, subjectCode, grade);
    }

    /** Cheapest grade plan for this semester to reach a target CGPA (or SGPA when only that is given). */
    public MarksService.MarksPlanDto marksPlan(long userId, BigDecimal targetCgpa, BigDecimal targetSgpa) {
        return marks.plan(userId, null, targetCgpa, targetSgpa, java.util.Map.of());
    }

    /** The student's marks, so a subject can be found by code or name. */
    public MarksService.MarksDto marks(long userId) { return marks.list(userId); }

    public List<PendingCheckin> pendingCheckins(long userId) { return checkins.pending(userId); }

    /** Classes on any date, with the holiday name when that day is one. */
    public DayClasses timetableDay(long userId, LocalDate date) {
        String holiday = holidayRepository.findByUserId(userId).stream().filter(h -> h.getDay().equals(date)).map(Holiday::getName).findFirst().orElse(null);
        List<TimetableService.ClassItem> classes = holiday != null ? List.of()
                : overBy(userId, date) ? List.of() : timetable.week(userId).days().getOrDefault(date.getDayOfWeek(), List.of());
        return new DayClasses(date, date.getDayOfWeek(), holiday, classes);
    }

    private boolean overBy(long userId, LocalDate date) {
        LocalDate last = semester.lastWorkingDay(userId);
        return last != null && date.isAfter(last);
    }

    /** The last classes the student marked one by one (imported totals have no single days). Newest first. */
    public History attendanceHistory(long userId, String subjectCode) {
        List<Marked> marked = checkins.recent(userId).stream()
                .filter(r -> subjectCode == null || subjectCode.isBlank() || r.subjectCode().equalsIgnoreCase(subjectCode))
                .map(r -> new Marked(r.date(), r.start(), r.subjectCode(), r.status())).toList();
        return new History(marked, "Only classes marked one by one. Older classes are inside the imported totals, without dates.");
    }

    /** Holidays from today on. */
    public List<HolidayDay> holidays(long userId) {
        return holidayRepository.findByUserId(userId).stream().filter(h -> !h.getDay().isBefore(today()))
                .sorted(Comparator.comparing(Holiday::getDay)).limit(15).map(h -> new HolidayDay(h.getDay(), h.getName())).toList();
    }

    public Rules myRules(long userId) {
        return new Rules(users.threshold(userId), users.clearPercent(userId));
    }

    /** Not a tool result by itself: names and codes, so short forms and typos can be matched. */
    List<SubjectInfo> subjects(long userId) { return attendance.subjectList(userId); }

    public record DayClasses(LocalDate date, DayOfWeek weekday, String holiday, List<TimetableService.ClassItem> classes) {
    }

    public record Marked(LocalDate date, LocalTime start, String subjectCode, CheckinStatus status) {
    }

    public record History(List<Marked> classes, String note) {
    }

    public record HolidayDay(LocalDate date, String name) {
    }

    /** clearPercent: null when the college has no condonation band. */
    public record Rules(int thresholdPercent, Integer clearPercent) {
    }

    /** Not a tool for the AI: the user's first name and today's date, for greetings. */
    String firstName(long userId) {
        String n = users.get(userId).getName().trim();
        return n.equalsIgnoreCase("guest") ? "" : n.split("\\s+")[0];
    }

    LocalDate today() {
        return LocalDate.now(clock);
    }

    int hour() {
        return java.time.LocalTime.now(clock).getHour();
    }
}
