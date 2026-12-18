package com.campusmate.exam;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamRepository extends JpaRepository<Exam, Long> {
    List<Exam> findByUserIdOrderByExamDateAscStartTimeAsc(Long userId);
    void deleteByUserId(Long userId);
}
