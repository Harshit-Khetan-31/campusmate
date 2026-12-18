package com.campusmate.gpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "grades")
public class Grade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private int semester;

    @Column(name = "subject_code", nullable = false, length = 20)
    private String subjectCode;

    @Column(nullable = false)
    private int credits;

    @Column(nullable = false, length = 3)
    private String grade;

    protected Grade() {
    }

    public Grade(Long userId, int semester, String subjectCode, int credits, String grade) {
        this.userId = userId;
        this.semester = semester;
        this.subjectCode = subjectCode;
        this.credits = credits;
        this.grade = grade;
    }

    public void update(int credits, String grade) {
        this.credits = credits;
        this.grade = grade;
    }

    public int getSemester() { return semester; }
    public String getSubjectCode() { return subjectCode; }
    public int getCredits() { return credits; }
    public String getGrade() { return grade; }
}
