package com.campusmate.user;

import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import com.campusmate.importer.SampleDataService;
import com.campusmate.user.UserService.UserDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

    public record SettingsRequest(@Min(50) @Max(100) int thresholdPercent) {
    }

    private final UserService users;
    private final SampleDataService sample;

    public MeController(UserService users, SampleDataService sample) {
        this.users = users;
        this.sample = sample;
    }

    @GetMapping("/me")
    public ApiResponse<UserDto> me() {
        return ApiResponse.ok(users.me(CurrentUser.id()));
    }

    @PatchMapping("/me/settings")
    public ApiResponse<UserDto> settings(@Valid @RequestBody SettingsRequest r) {
        return ApiResponse.ok(users.setThreshold(CurrentUser.id(), r.thresholdPercent()));
    }

    /** Replaces the signed-in user's data with the sample data. */
    @PostMapping("/demo/sample")
    public ApiResponse<Map<String, Map<String, Integer>>> loadSample() {
        return ApiResponse.ok(Map.of("imported", sample.loadInto(CurrentUser.id())));
    }
}
