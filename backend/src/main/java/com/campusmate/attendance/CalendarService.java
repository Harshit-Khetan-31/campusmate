package com.campusmate.attendance;

import com.campusmate.attendance.domain.ClassCalendar;
import com.campusmate.planner.Holiday;
import com.campusmate.planner.HolidayRepository;
import com.campusmate.timetable.Kind;
import com.campusmate.timetable.TimetableSlotRepository;
import com.campusmate.user.UserService;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Loads one student's {@link ClassCalendar}. Everything that counts classes gets them from here. */
@Service
public class CalendarService {

    private final TimetableSlotRepository slots;
    private final HolidayRepository holidays;
    private final SubjectRepository subjects;
    private final UserService users;

    public CalendarService(TimetableSlotRepository slots, HolidayRepository holidays, SubjectRepository subjects, UserService users) {
        this.slots = slots;
        this.holidays = holidays;
        this.subjects = subjects;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public ClassCalendar of(long userId) {
        return of(userId, subjects.findByUserIdOrderByCode(userId));
    }

    /** When the caller has already loaded the subjects. */
    ClassCalendar of(long userId, List<Subject> mine) {
        Map<String, Subject> byCode = mine.stream().collect(Collectors.toMap(Subject::getCode, s -> s, (a, b) -> a));
        List<ClassCalendar.Period> periods = slots.findByUserIdOrderByWeekdayAscStartTimeAsc(userId).stream()
                .map(s -> new ClassCalendar.Period(s.getWeekday(), s.getStartTime(), s.getEndTime(), s.getSubjectCode(),
                        s.getKind() == Kind.LAB || (byCode.containsKey(s.getSubjectCode()) && "LAB".equals(byCode.get(s.getSubjectCode()).getPart()))))
                .toList();
        return new ClassCalendar(periods, mine.stream().collect(Collectors.toMap(Subject::getCode, Subject::getLabCountsAs, (a, b) -> a)),
                holidays.findByUserId(userId).stream().map(Holiday::getDay).collect(Collectors.toSet()), users.get(userId).getLastWorkingDay());
    }
}
