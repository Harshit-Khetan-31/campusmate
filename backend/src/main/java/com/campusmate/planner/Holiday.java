package com.campusmate.planner;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "holidays")
public class Holiday {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDate day;

    @Column(nullable = false, length = 120)
    private String name;

    protected Holiday() {
    }

    public Holiday(Long userId, LocalDate day, String name) {
        this.userId = userId;
        this.day = day;
        this.name = name;
    }

    public LocalDate getDay() { return day; }
    public String getName() { return name; }
}
