package com.campusmate.exam;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ExamService {

    public record ExamDto(Long id, String subjectCode, String name, LocalDate date, LocalTime start, String room, long daysLeft) {
    }

    private final ExamRepository exams;
    private final Clock clock;

    public ExamService(ExamRepository exams, Clock clock) {
        this.exams = exams;
        this.clock = clock;
    }

    public List<ExamDto> upcoming(long userId) {
        LocalDate today = LocalDate.now(clock);
        return exams.findByUserIdOrderByExamDateAscStartTimeAsc(userId).stream()
                .filter(e -> !e.getExamDate().isBefore(today))
                .map(e -> new ExamDto(e.getId(), e.getSubjectCode(), e.getName(), e.getExamDate(), e.getStartTime(), e.getRoom(),
                        ChronoUnit.DAYS.between(today, e.getExamDate())))
                .toList();
    }
}
