package com.campusmate.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Row of attendance_summary: the totals the portal showed on {@code asOf}. Live numbers add records after that date. */
@Entity
@Table(name = "attendance_summary")
public class AttendanceBaseline {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "subject_code", nullable = false, length = 20)
    private String subjectCode;

    @Column(nullable = false)
    private int attended;

    @Column(nullable = false)
    private int total;

    @Column(name = "as_of", nullable = false)
    private LocalDate asOf;

    protected AttendanceBaseline() {
    }

    public AttendanceBaseline(Long userId, String subjectCode, int attended, int total, LocalDate asOf) {
        this.userId = userId;
        this.subjectCode = subjectCode;
        this.attended = attended;
        this.total = total;
        this.asOf = asOf;
    }

    public void update(int attended, int total, LocalDate asOf) {
        this.attended = attended;
        this.total = total;
        this.asOf = asOf;
    }

    public Long getId() { return id; }
    public String getSubjectCode() { return subjectCode; }
    public int getAttended() { return attended; }
    public int getTotal() { return total; }
    public LocalDate getAsOf() { return asOf; }
}
