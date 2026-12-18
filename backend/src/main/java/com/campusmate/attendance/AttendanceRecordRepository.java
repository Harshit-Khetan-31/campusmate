package com.campusmate.attendance;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {
    List<AttendanceRecord> findByUserId(Long userId);

    Optional<AttendanceRecord> findByIdAndUserId(Long id, Long userId);

    List<AttendanceRecord> findTop20ByUserIdAndSourceInOrderByClassDateDescSlotStartDesc(Long userId, List<RecordSource> sources);

    Optional<AttendanceRecord> findByUserIdAndClassDateAndSubjectCodeAndSlotStart(Long userId, LocalDate date, String code, LocalTime start);

    Optional<AttendanceRecord> findByUserIdAndClassDateAndSubjectCodeAndSlotStartIsNull(Long userId, LocalDate date, String code);

    /** The one record for this class, if any (a null start means "whole day", as in daily imports). */
    default Optional<AttendanceRecord> findSlot(Long userId, LocalDate date, String code, LocalTime start) {
        return start == null
                ? findByUserIdAndClassDateAndSubjectCodeAndSlotStartIsNull(userId, date, code)
                : findByUserIdAndClassDateAndSubjectCodeAndSlotStart(userId, date, code, start);
    }

    void deleteByUserId(Long userId);

    void deleteByUserIdAndSource(Long userId, RecordSource source);
}
