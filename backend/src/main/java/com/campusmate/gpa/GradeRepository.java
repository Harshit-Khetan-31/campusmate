package com.campusmate.gpa;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GradeRepository extends JpaRepository<Grade, Long> {
    List<Grade> findByUserIdOrderBySemesterAscSubjectCodeAsc(Long userId);
    java.util.Optional<Grade> findByUserIdAndSemesterAndSubjectCode(Long userId, int semester, String subjectCode);
    void deleteByUserId(Long userId);
}
