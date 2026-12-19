package com.campusmate.gpa;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubjectMarkRepository extends JpaRepository<SubjectMark, Long> {
    List<SubjectMark> findByUserIdOrderBySemesterAscSubjectCodeAsc(Long userId);
    List<SubjectMark> findByUserIdAndSemesterOrderBySubjectCodeAsc(Long userId, int semester);
    Optional<SubjectMark> findByUserIdAndSemesterAndSubjectCode(Long userId, int semester, String subjectCode);
    void deleteByUserId(Long userId);
    void deleteByUserIdAndSemesterIn(Long userId, Collection<Integer> semesters);
}
