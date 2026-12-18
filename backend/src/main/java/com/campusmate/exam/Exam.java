package com.campusmate.exam;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "exams")
public class Exam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "subject_code", nullable = false, length = 20)
    private String subjectCode;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "exam_date", nullable = false)
    private LocalDate examDate;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(length = 40)
    private String room;

    protected Exam() {
    }

    public Exam(Long userId, String subjectCode, String name, LocalDate examDate, LocalTime startTime, String room) {
        this.userId = userId;
        this.subjectCode = subjectCode;
        this.name = name;
        this.examDate = examDate;
        this.startTime = startTime;
        this.room = room;
    }

    public Long getId() { return id; }
    public String getSubjectCode() { return subjectCode; }
    public String getName() { return name; }
    public LocalDate getExamDate() { return examDate; }
    public LocalTime getStartTime() { return startTime; }
    public String getRoom() { return room; }
}
