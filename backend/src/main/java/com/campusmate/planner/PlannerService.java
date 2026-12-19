package com.campusmate.planner;

import com.campusmate.attendance.AttendanceBaselineRepository;
import com.campusmate.attendance.AttendanceRecordRepository;
import com.campusmate.attendance.domain.AttendanceLedger;
import com.campusmate.planner.domain.SkipPlanner;
import com.campusmate.planner.domain.SkipPlanner.PlannedClass;
import com.campusmate.planner.domain.SkipPlanner.PlannerResult;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.timetable.TimetableSlotRepository;
import com.campusmate.user.UserService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads the signed-in user's timetable, holidays and live counts, then asks {@link SkipPlanner}. */
@Service
@Transactional(readOnly = true)
public class PlannerService {

    private final TimetableSlotRepository slots;
    private final HolidayRepository holidays;
    private final AttendanceBaselineRepository baselines;
    private final AttendanceRecordRepository records;
    private final UserService users;

    public PlannerService(TimetableSlotRepository slots, HolidayRepository holidays, AttendanceBaselineRepository baselines,
                          AttendanceRecordRepository records, UserService users) {
        this.slots = slots;
        this.holidays = holidays;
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
        Map<DayOfWeek, List<PlannedClass>> tt = new EnumMap<>(DayOfWeek.class);
        slots.findByUserIdOrderByWeekdayAscStartTimeAsc(userId).forEach(s ->
                tt.computeIfAbsent(s.getWeekday(), k -> new ArrayList<>()).add(new PlannedClass(s.getStartTime(), s.getSubjectCode())));
        if (tt.isEmpty()) {
            throw new CampusMateException(ErrorCode.NO_DATA, "Add your timetable first, then I can plan days off.");
        }
        Set<LocalDate> off = holidays.findByUserId(userId).stream().map(Holiday::getDay).collect(Collectors.toSet());
        Map<String, SkipPlanner.Counts> current = new TreeMap<>();
        AttendanceLedger.liveCounts(
                        baselines.findByUserId(userId).stream().map(b -> new AttendanceLedger.Baseline(b.getSubjectCode(), b.getAttended(), b.getTotal(), b.getAsOf())).toList(),
                        records.findByUserId(userId).stream().map(r -> new AttendanceLedger.Mark(r.getSubjectCode(), r.getClassDate(), r.getSlotStart(), r.getStatus())).toList())
                .forEach((code, c) -> current.put(code, new SkipPlanner.Counts(c.attended(), c.total())));
        try {
            Integer clear = users.clearPercent(userId);
            boolean useClear = clear != null && (stayClear == null || stayClear);
            return SkipPlanner.plan(from, to, tt, off, current, useClear ? clear : users.threshold(userId));
        } catch (IllegalArgumentException e) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }
    }
}
