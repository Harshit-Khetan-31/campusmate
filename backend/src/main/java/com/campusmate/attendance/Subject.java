package com.campusmate.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "subjects")
public class Subject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false)
    private int credits;

    @Column(length = 120)
    private String faculty;

    @Column(name = "component_of", length = 20)
    private String componentOf;

    @Column(length = 6)
    private String part;

    /** Attendances one lab session counts as. */
    @Column(name = "lab_counts_as", nullable = false)
    private int labCountsAs = 1;

    protected Subject() {
    }

    public Subject(Long userId, String code, String name, int credits, String faculty) {
        this.userId = userId;
        this.code = code;
        this.name = name;
        this.credits = credits;
        this.faculty = faculty;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public int getCredits() { return credits; }
    public String getFaculty() { return faculty; }
    public String getComponentOf() { return componentOf; }
    public String getPart() { return part; }
    public int getLabCountsAs() { return labCountsAs; }
    public void setLabCountsAs(int labCountsAs) { this.labCountsAs = labCountsAs; }
    public void setComponent(String componentOf, String part) {
        this.componentOf = componentOf;
        this.part = part;
    }
    public void update(String name, int credits, String faculty) {
        this.name = name;
        this.credits = credits;
        this.faculty = faculty;
    }
}
