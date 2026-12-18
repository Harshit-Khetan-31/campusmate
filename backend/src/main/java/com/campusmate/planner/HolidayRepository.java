package com.campusmate.planner;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {
    List<Holiday> findByUserId(Long userId);
    boolean existsByUserIdAndDay(Long userId, java.time.LocalDate day);
    void deleteByUserId(Long userId);
}
