package com.campusmate.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "threshold_percent", nullable = false)
    private int thresholdPercent = 75;

    @Column(name = "clear_percent")
    private Integer clearPercent;

    @Column(name = "last_working_day")
    private java.time.LocalDate lastWorkingDay;

    @Column(name = "total_semesters", nullable = false)
    private int totalSemesters = 8;

    @Column(name = "planned_credits")
    private Integer plannedCredits;

    /** Read-only here: only UserRepository.raiseTokenVersion changes it, so saving settings can never put an old number back. */
    @Column(name = "token_version", insertable = false, updatable = false)
    private int tokenVersion;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    protected User() {
    }

    public User(String name, String email, String passwordHash) {
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public int getThresholdPercent() { return thresholdPercent; }
    public void setThresholdPercent(int thresholdPercent) { this.thresholdPercent = thresholdPercent; }
    public int getTokenVersion() { return tokenVersion; }
    public Integer getClearPercent() { return clearPercent; }
    public void setClearPercent(Integer clearPercent) { this.clearPercent = clearPercent; }
    public java.time.LocalDate getLastWorkingDay() { return lastWorkingDay; }
    public void setLastWorkingDay(java.time.LocalDate day) { this.lastWorkingDay = day; }
    public int getTotalSemesters() { return totalSemesters; }
    public Integer getPlannedCredits() { return plannedCredits; }

    public void setPlanning(int totalSemesters, Integer plannedCredits) {
        this.totalSemesters = totalSemesters;
        this.plannedCredits = plannedCredits;
    }

    public boolean isDemo() { return email.endsWith("@demo.campusmate.local"); }
}
