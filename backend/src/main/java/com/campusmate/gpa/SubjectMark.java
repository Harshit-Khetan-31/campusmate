package com.campusmate.gpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Marks for one subject in one semester: internal marks, and (once the exam is over) the exam marks and the grade. */
@Entity
@Table(name = "subject_marks")
public class SubjectMark {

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

    @Column(name = "cie_obtained", nullable = false)
    private int cieObtained;

    @Column(name = "cie_max", nullable = false)
    private int cieMax;

    @Column(name = "see_raw")
    private Integer seeRaw;

    @Column(length = 3)
    private String grade;

    protected SubjectMark() {
    }

    public SubjectMark(Long userId, int semester, String subjectCode, int credits, int cieObtained, int cieMax,
                       Integer seeRaw, String grade) {
        this.userId = userId;
        this.semester = semester;
        this.subjectCode = subjectCode;
        update(credits, cieObtained, cieMax, seeRaw, grade);
    }

    public void update(int credits, int cieObtained, int cieMax, Integer seeRaw, String grade) {
        this.credits = credits;
        this.cieObtained = cieObtained;
        this.cieMax = cieMax;
        this.seeRaw = seeRaw;
        this.grade = grade;
    }

    public int getSemester() { return semester; }
    public String getSubjectCode() { return subjectCode; }
    public int getCredits() { return credits; }
    public int getCieObtained() { return cieObtained; }
    public int getCieMax() { return cieMax; }
    public Integer getSeeRaw() { return seeRaw; }
    public String getGrade() { return grade; }
}
