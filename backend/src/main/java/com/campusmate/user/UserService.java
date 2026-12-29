package com.campusmate.user;

import com.campusmate.attendance.AttendanceBaselineRepository;
import com.campusmate.attendance.AttendanceRecordRepository;
import com.campusmate.attendance.SubjectRepository;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    /** What the frontend gets about the signed-in user. */
    public record UserDto(Long id, String name, String email, int thresholdPercent, Integer clearPercent, LocalDate lastWorkingDay, boolean hasData, boolean demo) {
    }

    private final UserRepository users;
    private final SubjectRepository subjects;
    private final AttendanceBaselineRepository baselines;
    private final AttendanceRecordRepository records;
    private final Clock clock;

    public UserService(UserRepository users, SubjectRepository subjects, AttendanceBaselineRepository baselines,
                       AttendanceRecordRepository records, Clock clock) {
        this.users = users;
        this.subjects = subjects;
        this.baselines = baselines;
        this.records = records;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public User get(long userId) {
        return users.findById(userId).orElseThrow(() -> new CampusMateException(ErrorCode.UNAUTHENTICATED, "Please log in again."));
    }

    @Transactional(readOnly = true)
    public int threshold(long userId) {
        return get(userId).getThresholdPercent();
    }

    @Transactional(readOnly = true)
    public UserDto me(long userId) {
        return toDto(get(userId));
    }

    /** The percent from which attendance is "clear" (the college's minimum requirement), or null when the student has no condonation band. */
    @Transactional(readOnly = true)
    public Integer clearPercent(long userId) {
        return get(userId).getClearPercent();
    }

    @Transactional
    public UserDto setRule(long userId, int percent, Integer clearPercent) {
        if (percent < 50 || percent > 100) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Attendance rule must be between 50 and 100.");
        }
        if (clearPercent != null && (clearPercent <= percent || clearPercent > 100)) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED,
                    "The clear percent must be above your rule (" + percent + "%) and at most 100.");
        }
        User u = get(userId);
        u.setThresholdPercent(percent);
        u.setClearPercent(clearPercent);
        return toDto(u);
    }

    /** The last day with classes this semester; null = not known. */
    @Transactional
    public UserDto setLastWorkingDay(long userId, LocalDate day) {
        LocalDate today = LocalDate.now(clock);
        if (day != null && (day.isBefore(today.minusYears(1)) || day.isAfter(today.plusYears(1)))) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "The last working day must be within a year from today.");
        }
        User u = get(userId);
        u.setLastWorkingDay(day);
        return toDto(u);
    }

    /** New timetable: a semester that is over must not hide the new classes. */
    @Transactional
    public void newSemester(long userId) {
        User u = get(userId);
        if (u.getLastWorkingDay() != null && u.getLastWorkingDay().isBefore(LocalDate.now(clock))) {
            u.setLastWorkingDay(null);
        }
    }

    public UserDto toDto(User u) {
        boolean hasData = !subjects.findByUserIdOrderByCode(u.getId()).isEmpty()
                || !baselines.findByUserId(u.getId()).isEmpty()
                || !records.findByUserId(u.getId()).isEmpty();
        return new UserDto(u.getId(), u.getName(), u.getEmail(), u.getThresholdPercent(), u.getClearPercent(), u.getLastWorkingDay(), hasData, u.isDemo());
    }
}
