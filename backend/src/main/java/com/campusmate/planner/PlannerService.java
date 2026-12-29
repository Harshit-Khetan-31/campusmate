package com.campusmate.planner;

import com.campusmate.attendance.AttendanceBaselineRepository;
import com.campusmate.attendance.AttendanceRecordRepository;
import com.campusmate.attendance.CalendarService;
import com.campusmate.attendance.domain.AttendanceLedger;
import com.campusmate.attendance.domain.ClassCalendar;
import com.campusmate.planner.domain.SkipPlanner;
import com.campusmate.planner.domain.SkipPlanner.PlannedClass;
import com.campusmate.planner.domain.SkipPlanner.PlannerResult;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.user.UserService;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads the signed-in user's timetable, holidays and live counts, then asks {@link SkipPlanner}. */
@Service
@Transactional(readOnly = true)
public class PlannerService {

    private final CalendarService calendars;
    private final AttendanceBaselineRepository baselines;
    private final AttendanceRecordRepository records;
    private final UserService users;

    public PlannerService(CalendarService calendars, AttendanceBaselineRepository baselines,
                          AttendanceRecordRepository records, UserService users) {
        this.calendars = calendars;
        this.baselines = baselines;
        this.records = records;
        this.users = users;
    }

    /** Plans against the clear percent (e.g. 85%) when the student has one, otherwise against their rule. */
    public PlannerResult daysOff(long userId, LocalDate from, LocalDate to) {
        return daysOff(userId, from, to, null);
    }

    /**
     * @param stayClear true: keep every subject at the clear percent or more (needs the student to have one);
     *                  false: keep every subject at their rule (e.g. 75%, the condonation band is allowed);
     *                  null: stay clear when the student has a clear percent, else the rule.
     */
    public PlannerResult daysOff(long userId, LocalDate from, LocalDate to, Boolean stayClear) {
        ClassCalendar calendar = calendars.of(userId);
        if (calendar.week().isEmpty()) {
            throw new CampusMateException(ErrorCode.NO_DATA, "Add your timetable first, then I can plan days off.");
        }
        Map<String, SkipPlanner.Counts> current = new TreeMap<>();
        AttendanceLedger.liveCounts(
                        baselines.findByUserId(userId).stream().map(b -> new AttendanceLedger.Baseline(b.getSubjectCode(), b.getAttended(), b.getTotal(), b.getAsOf())).toList(),
                        calendar.weigh(records.findByUserId(userId).stream().map(r -> new AttendanceLedger.Mark(r.getSubjectCode(), r.getClassDate(), r.getSlotStart(), r.getStatus())).toList()))
                .forEach((code, c) -> current.put(code, new SkipPlanner.Counts(c.attended(), c.total())));
        try {
            Integer clear = users.clearPercent(userId);
            boolean useClear = clear != null && (stayClear == null || stayClear);
            return SkipPlanner.plan(from, to, d -> calendar.on(d).stream().map(s -> new PlannedClass(s.start(), s.subjectCode(), s.countsAs())).toList(), current, useClear ? clear : users.threshold(userId));
        } catch (IllegalArgumentException e) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }
    }
}
