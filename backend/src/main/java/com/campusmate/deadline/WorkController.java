package com.campusmate.deadline;

import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import com.campusmate.deadline.DeadlineService.DeadlineDto;
import com.campusmate.exam.ExamService;
import com.campusmate.exam.ExamService.ExamDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Deadlines and exams: the "Work" tab. */
@RestController
public class WorkController {

    public record DoneRequest(@NotNull Boolean done) {
    }

    private final DeadlineService deadlines;
    private final ExamService exams;

    public WorkController(DeadlineService deadlines, ExamService exams) {
        this.deadlines = deadlines;
        this.exams = exams;
    }

    @GetMapping("/deadlines")
    public ApiResponse<List<DeadlineDto>> deadlines(@RequestParam(defaultValue = "14") int days) {
        return ApiResponse.ok(deadlines.list(CurrentUser.id(), days));
    }

    @PatchMapping("/deadlines/{id}")
    public ApiResponse<DeadlineDto> done(@PathVariable long id, @Valid @RequestBody DoneRequest r) {
        return ApiResponse.ok(deadlines.setDone(CurrentUser.id(), id, r.done()));
    }

    @GetMapping("/exams/upcoming")
    public ApiResponse<List<ExamDto>> exams() {
        return ApiResponse.ok(exams.upcoming(CurrentUser.id()));
    }
}
