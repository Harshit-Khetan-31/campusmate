# Data import formats
UTF-8 CSV or .xlsx (first sheet), header row required, max 2 MB. Download templates from `/api/import/templates/{type}`.
Dates `YYYY-MM-DD`, times `HH:mm` (24 h), weekdays `MONDAY…SATURDAY`. Examples in `sample-data/`.

| type | columns | notes |
|---|---|---|
| subjects | code,name,credits,faculty | code unique per user |
| timetable | weekday,start,end,subject_code,room,kind | kind = LECTURE/LAB/TUTORIAL |
| attendance-daily | date,subject_code,status | status = P / A / L (L = leave, counted per college rule) |
| attendance-summary | subject_code,attended,total,as_of | quick option if the portal only shows totals |
| deadlines | title,subject_code,due_date | |
| exams | subject_code,name,date,start,room | |
| grades | semester,subject_code,credits,grade | grade = O, A+, A, B+, B, C, P, F (10-point scale); PP (passed) / NP (not passed) only for 0-credit pass/fail courses, shown but never counted in SGPA/CGPA |
| holidays | date,name | no classes counted on these dates |

Rejected rows (with reason): missing column, bad date/time, unknown subject_code, attended > total, negative numbers,
duplicate (date, subject, slot), status not P/A/L, unknown grade, PP/NP with credits above 0. If the portal export has other column names, write a small mapping in
`importer/ColumnAliases.java` rather than editing the file by hand.
