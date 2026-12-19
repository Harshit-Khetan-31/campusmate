package com.campusmate.planner;

import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import com.campusmate.planner.domain.SkipPlanner.PlannerResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PlannerController {

    /** stayClear: leave out to stay clear when your college has a clear band; false to plan against your rule only. */
    public record DaysOffRequest(@NotNull LocalDate from, @NotNull LocalDate to, Boolean stayClear) {
    }

    private final PlannerService planner;

    public PlannerController(PlannerService planner) {
        this.planner = planner;
    }

    @PostMapping("/planner/days-off")
    public ApiResponse<PlannerResult> daysOff(@Valid @RequestBody DaysOffRequest r) {
        return ApiResponse.ok(planner.daysOff(CurrentUser.id(), r.from(), r.to(), r.stayClear()));
    }
}
