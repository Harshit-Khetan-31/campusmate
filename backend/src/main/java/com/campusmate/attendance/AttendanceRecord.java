package com.campusmate.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/** One class held on a date: from a daily import, a one-tap check-in, or a confirm button in chat. */
@Entity
@Table(name = "attendance_records")
public class AttendanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "class_date", nullable = false)
    private LocalDate classDate;

    @Column(name = "subject_code", nullable = false, length = 20)
    private String subjectCode;

    @Column(name = "slot_start")
    private LocalTime slotStart;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RecordStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RecordSource source;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected AttendanceRecord() {
    }

    public AttendanceRecord(Long userId, LocalDate classDate, String subjectCode, LocalTime slotStart,
                            RecordStatus status, RecordSource source) {
        this.userId = userId;
        this.classDate = classDate;
        this.subjectCode = subjectCode;
        this.slotStart = slotStart;
        this.status = status;
        this.source = source;
    }

    public void mark(RecordStatus status, RecordSource source) {
        this.status = status;
        this.source = source;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public LocalDate getClassDate() { return classDate; }
    public String getSubjectCode() { return subjectCode; }
    public LocalTime getSlotStart() { return slotStart; }
    public RecordStatus getStatus() { return status; }
    public RecordSource getSource() { return source; }
}
