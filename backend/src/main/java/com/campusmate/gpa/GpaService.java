package com.campusmate.gpa;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.gpa.domain.GpaMath;
import com.campusmate.gpa.domain.GpaMath.GpaSummary;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import com.campusmate.gpa.domain.GradeScale;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class GpaService {

    public record SemesterDto(int sem, BigDecimal sgpa, int credits) {
    }

    public record GpaDto(List<SemesterDto> semesters, BigDecimal cgpa, int totalCredits) {
    }

    private final GradeRepository grades;

    public GpaService(GradeRepository grades) {
        this.grades = grades;
    }

    public GpaDto gpa(long userId) {
        GpaSummary s = summary(userId);
        return new GpaDto(s.semesters().stream().map(x -> new SemesterDto(x.semester(), x.sgpa(), x.credits())).toList(),
                s.cgpa(), s.totalCredits());
    }

    public TargetResult target(long userId, BigDecimal targetCgpa, int nextSemCredits) {
        GpaSummary s = summary(userId);
        try {
            return GpaMath.target(targetCgpa, s.cgpa(), s.totalCredits(), nextSemCredits, GradeScale.TEN_POINT);
        } catch (IllegalArgumentException e) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }
    }

    private GpaSummary summary(long userId) {
        List<GpaMath.GradeEntry> entries = grades.findByUserIdOrderBySemesterAscSubjectCodeAsc(userId).stream()
                .map(g -> new GpaMath.GradeEntry(g.getSemester(), g.getSubjectCode(), g.getCredits(), g.getGrade()))
                .toList();
        return GpaMath.summarize(entries, GradeScale.TEN_POINT);
    }
}
