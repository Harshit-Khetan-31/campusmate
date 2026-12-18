package com.campusmate.timetable;

import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TimetableController {

    private final TimetableService timetable;

    public TimetableController(TimetableService timetable) {
        this.timetable = timetable;
    }

    @GetMapping("/timetable/today")
    public ApiResponse<TimetableService.Today> today() {
        return ApiResponse.ok(timetable.today(CurrentUser.id()));
    }

    @GetMapping("/timetable/week")
    public ApiResponse<TimetableService.Week> week() {
        return ApiResponse.ok(timetable.week(CurrentUser.id()));
    }
}
