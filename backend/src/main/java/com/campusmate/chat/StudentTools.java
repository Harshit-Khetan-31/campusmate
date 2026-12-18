package com.campusmate.chat;

import com.campusmate.attendance.AttendanceDtos.AttendanceSummary;
import com.campusmate.attendance.AttendanceDtos.PendingCheckin;
import com.campusmate.attendance.AttendanceDtos.SubjectAttendance;
import com.campusmate.attendance.AttendanceDtos.WhatIfResult;
import com.campusmate.attendance.AttendanceService;
import com.campusmate.attendance.CheckinService;
import com.campusmate.deadline.DeadlineService;
import com.campusmate.deadline.DeadlineService.DeadlineDto;
import com.campusmate.exam.ExamService;
import com.campusmate.exam.ExamService.ExamDto;
import com.campusmate.gpa.GpaService;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import com.campusmate.planner.PlannerService;
import com.campusmate.planner.domain.SkipPlanner.PlannerResult;
import com.campusmate.timetable.TimetableService;
import com.campusmate.user.UserService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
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
    private final UserService users;
    private final Clock clock;

    public StudentTools(AttendanceService attendance, CheckinService checkins, PlannerService planner,
                        TimetableService timetable, DeadlineService deadlines, ExamService exams, GpaService gpa,
                        UserService users, Clock clock) {
        this.attendance = attendance;
        this.checkins = checkins;
        this.planner = planner;
        this.timetable = timetable;
        this.deadlines = deadlines;
        this.exams = exams;
        this.gpa = gpa;
        this.users = users;
        this.clock = clock;
    }

    public AttendanceSummary attendanceSummary(long userId) { return attendance.summary(userId); }

    public SubjectAttendance safeToSkip(long userId, String subjectCode) { return attendance.subject(userId, subjectCode); }

    public WhatIfResult whatIf(long userId, String subjectCode, int attendNext, int missNext) {
        return attendance.whatIf(userId, subjectCode, attendNext, missNext);
    }

    public PlannerResult daysOff(long userId, LocalDate from, LocalDate to) { return planner.daysOff(userId, from, to); }

    public TimetableService.Today todayClasses(long userId) { return timetable.today(userId); }

    public TimetableService.Week weekTimetable(long userId) { return timetable.week(userId); }

    public List<DeadlineDto> deadlines(long userId, int days) { return deadlines.list(userId, days); }

    public List<ExamDto> upcomingExams(long userId) { return exams.upcoming(userId); }

    public GpaService.GpaDto gpa(long userId) { return gpa.gpa(userId); }

    public TargetResult gpaTarget(long userId, BigDecimal targetCgpa, int nextSemCredits) {
        return gpa.target(userId, targetCgpa, nextSemCredits);
    }

    public List<PendingCheckin> pendingCheckins(long userId) { return checkins.pending(userId); }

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
