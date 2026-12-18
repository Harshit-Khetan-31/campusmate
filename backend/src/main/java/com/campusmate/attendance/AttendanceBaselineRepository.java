package com.campusmate.attendance;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceBaselineRepository extends JpaRepository<AttendanceBaseline, Long> {
    List<AttendanceBaseline> findByUserId(Long userId);
    Optional<AttendanceBaseline> findByUserIdAndSubjectCode(Long userId, String subjectCode);
    void deleteByUserId(Long userId);
}
