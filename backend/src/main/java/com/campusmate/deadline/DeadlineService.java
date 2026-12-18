package com.campusmate.deadline;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeadlineService {

    public record DeadlineDto(Long id, String title, String subjectCode, LocalDate due, long daysLeft, boolean done) {
    }

    private final DeadlineRepository deadlines;
    private final Clock clock;

    public DeadlineService(DeadlineRepository deadlines, Clock clock) {
        this.deadlines = deadlines;
        this.clock = clock;
    }

    /** Open and recently done items due within {@code days} days (0 = everything), overdue ones included. */
    @Transactional(readOnly = true)
    public List<DeadlineDto> list(long userId, int days) {
        LocalDate today = LocalDate.now(clock);
        return deadlines.findByUserIdOrderByDueDate(userId).stream()
                .filter(d -> days <= 0 || !d.getDueDate().isAfter(today.plusDays(days)))
                .filter(d -> !(d.isDone() && d.getDueDate().isBefore(today.minusDays(7))))
                .map(d -> dto(d, today))
                .toList();
    }

    @Transactional
    public DeadlineDto setDone(long userId, long id, boolean done) {
        Deadline d = deadlines.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new CampusMateException(ErrorCode.NOT_FOUND, "Deadline not found."));
        d.setDone(done);
        return dto(d, LocalDate.now(clock));
    }

    private static DeadlineDto dto(Deadline d, LocalDate today) {
        return new DeadlineDto(d.getId(), d.getTitle(), d.getSubjectCode(), d.getDueDate(),
                ChronoUnit.DAYS.between(today, d.getDueDate()), d.isDone());
    }
}
