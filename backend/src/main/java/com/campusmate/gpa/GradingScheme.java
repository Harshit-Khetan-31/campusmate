package com.campusmate.gpa;

import com.campusmate.gpa.domain.MarksScheme;
import com.campusmate.gpa.domain.MarksScheme.Band;
import com.campusmate.gpa.domain.MarksScheme.SeeRounding;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/** A student's own grading scheme (how CIE + SEE marks become a grade). One per user; absent means "use the typical one". */
@Entity
@Table(name = "grading_schemes")
public class GradingScheme {

    @Embeddable
    public static class BandRow {
        @Column(name = "grade", nullable = false, length = 3)
        private String grade;
        @Column(name = "min_total", nullable = false)
        private int minTotal;
        @Column(name = "points", nullable = false)
        private int points;

        protected BandRow() {
        }

        BandRow(String grade, int minTotal, int points) {
            this.grade = grade;
            this.minTotal = minTotal;
            this.points = points;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(name = "cie_max", nullable = false)
    private int cieMax;

    @Column(name = "see_raw_max", nullable = false)
    private int seeRawMax;

    @Column(name = "see_scaled_max", nullable = false)
    private int seeScaledMax;

    @Column(name = "min_cie", nullable = false)
    private int minCie;

    @Column(name = "min_see_raw", nullable = false)
    private int minSeeRaw;

    @Column(name = "min_total", nullable = false)
    private int minTotal;

    @Enumerated(EnumType.STRING)
    @Column(name = "see_rounding", nullable = false, length = 10)
    private SeeRounding rounding;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "grade_bands", joinColumns = @JoinColumn(name = "scheme_id"))
    private List<BandRow> bands = new ArrayList<>();

    protected GradingScheme() {
    }

    public GradingScheme(Long userId, MarksScheme s) {
        this.userId = userId;
        apply(s);
    }

    public void apply(MarksScheme s) {
        this.name = s.name();
        this.cieMax = s.cieMax();
        this.seeRawMax = s.seeRawMax();
        this.seeScaledMax = s.seeScaledMax();
        this.minCie = s.minCie();
        this.minSeeRaw = s.minSeeRaw();
        this.minTotal = s.minTotal();
        this.rounding = s.rounding();
        this.bands.clear();
        for (Band b : s.bands()) {
            this.bands.add(new BandRow(b.grade(), b.minTotal(), b.points()));
        }
    }

    public MarksScheme toDomain() {
        return new MarksScheme(name, cieMax, seeRawMax, seeScaledMax, minCie, minSeeRaw, minTotal, rounding,
                bands.stream().map(b -> new Band(b.grade, b.minTotal, b.points)).toList());
    }
}
