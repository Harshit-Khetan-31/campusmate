package com.campusmate.attendance.domain;

import java.util.Collection;

/**
 * The college's three attendance bands: the clear percent (85) is the minimum requirement; below it but at least the floor
 * (75) the student can apply for condonation by the HOD; below the floor is not eligible.
 * Shown as TEXT next to every number, like {@link AttendanceStatus}.
 */
public enum AttendanceZone {
    /** At least the clear percent: the requirement is met. */
    CLEAR,
    /** At least the floor but below the clear percent: eligible only if the HOD condones it. */
    CONDONATION,
    /** Below the floor. */
    NOT_ELIGIBLE,
    /** No classes held yet. */
    NO_CLASSES;

    /** The weakest zone among the parts of one course (theory and lab must each meet the rule). */
    public static AttendanceZone worst(Collection<AttendanceZone> parts) {
        AttendanceZone worst = NO_CLASSES;
        for (AttendanceZone z : parts) {
            if (z == NO_CLASSES) {
                continue;
            }
            if (worst == NO_CLASSES || z.ordinal() > worst.ordinal()) {
                worst = z;
            }
        }
        return worst;
    }
}
