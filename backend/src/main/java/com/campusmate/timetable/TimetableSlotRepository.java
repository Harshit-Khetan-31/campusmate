package com.campusmate.timetable;

import java.time.DayOfWeek;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TimetableSlotRepository extends JpaRepository<TimetableSlot, Long> {
    List<TimetableSlot> findByUserIdOrderByWeekdayAscStartTimeAsc(Long userId);
    List<TimetableSlot> findByUserIdAndWeekdayOrderByStartTime(Long userId, DayOfWeek weekday);
    void deleteByUserId(Long userId);
}
