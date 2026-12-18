package com.campusmate.timetable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.LocalTime;

@Entity
@Table(name = "timetable_slots")
public class TimetableSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DayOfWeek weekday;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "subject_code", nullable = false, length = 20)
    private String subjectCode;

    @Column(length = 40)
    private String room;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Kind kind;

    protected TimetableSlot() {
    }

    public TimetableSlot(Long userId, DayOfWeek weekday, LocalTime startTime, LocalTime endTime,
                         String subjectCode, String room, Kind kind) {
        this.userId = userId;
        this.weekday = weekday;
        this.startTime = startTime;
        this.endTime = endTime;
        this.subjectCode = subjectCode;
        this.room = room;
        this.kind = kind;
    }

    public Long getId() { return id; }
    public DayOfWeek getWeekday() { return weekday; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public String getSubjectCode() { return subjectCode; }
    public String getRoom() { return room; }
    public Kind getKind() { return kind; }
}
