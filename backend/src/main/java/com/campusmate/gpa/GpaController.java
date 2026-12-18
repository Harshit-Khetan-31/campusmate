package com.campusmate.gpa;

import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GpaController {

    public record TargetRequest(@NotNull @DecimalMin("0") @DecimalMax("10") BigDecimal targetCgpa,
                                @Min(1) @Max(60) int nextSemCredits) {
    }

    private final GpaService gpa;

    public GpaController(GpaService gpa) {
        this.gpa = gpa;
    }

    @GetMapping("/gpa")
    public ApiResponse<GpaService.GpaDto> gpa() {
        return ApiResponse.ok(gpa.gpa(CurrentUser.id()));
    }

    @PostMapping("/gpa/target")
    public ApiResponse<TargetResult> target(@Valid @RequestBody TargetRequest r) {
        return ApiResponse.ok(gpa.target(CurrentUser.id(), r.targetCgpa(), r.nextSemCredits()));
    }
}
