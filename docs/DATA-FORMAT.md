# Data import formats
UTF-8 CSV or .xlsx (first sheet), header row required, max 2 MB. Download templates from `/api/import/templates/{type}`.
Dates `YYYY-MM-DD`, times `HH:mm` (24 h), weekdays `MONDAY…SATURDAY`. Examples in `sample-data/`.

| type | columns | notes |
|---|---|---|
| subjects | code,name,credits,faculty,component_of,part | code unique per user. For an integrated course (theory + lab), add the lab as its own subject with `component_of` = the main subject's code and `part` = LAB (or THEORY); each part keeps its own attendance. Leave both empty for a normal subject |
| timetable | weekday,start,end,subject_code,room,kind | kind = LECTURE/LAB/TUTORIAL. `subject_code` may be the code or just the name or abbreviation (OS, CHE, "MAT (T/P)"): it is matched to your subjects or becomes a new subject, so the timetable can come before the attendance |
| attendance-daily | date,subject_code,status | status = P / A / L (L = leave, counted per college rule) |
| attendance-summary | subject_code,attended,total,as_of | quick option if the portal only shows totals. `subject_code` may be a name too (same matching as the timetable) |
| deadlines | title,subject_code,due_date | |
| exams | subject_code,name,date,start,room | |
| grades | semester,subject_code,credits,grade | grade = O, A+, A, B+, B, C, P, F (10-point scale); PP (passed) / NP (not passed) only for 0-credit pass/fail courses, shown but never counted in SGPA/CGPA |
| marks | semester,subject_code,credits,cie_obtained,cie_max,see_raw,grade | internal marks per subject; `see_raw` (exam marks before scaling) and `grade` stay empty until the exam is over. Finished rows are used to check your grading scheme. 0-credit courses use credits 0 |
| holidays | date,name | no classes counted on these dates |

Importing `grades` or `marks` with "replace" swaps only the semesters that are in the file, so adding semester 2 never removes semester 1.

Rejected rows (with reason): missing column, bad date/time, unknown subject_code, attended > total, negative numbers,
duplicate (date, subject, slot), status not P/A/L, unknown grade, PP/NP with credits above 0, cie_obtained above cie_max. If the portal export has other column names, write a small mapping in
`importer/ColumnAliases.java` rather than editing the file by hand.
