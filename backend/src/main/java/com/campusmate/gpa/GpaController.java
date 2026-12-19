package com.campusmate.gpa;

import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import com.campusmate.gpa.domain.GpaMath.TargetResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GpaController {

    public record TargetRequest(@NotNull @DecimalMin("0") @DecimalMax("10") BigDecimal targetCgpa,
                                @Min(1) @Max(60) int nextSemCredits) {
    }

    public record TargetPlanRequest(@NotNull @DecimalMin("0") @DecimalMax("10") BigDecimal targetCgpa) {
    }

    public record SettingsRequest(@Min(1) @Max(12) int totalSemesters, @Min(1) @Max(60) Integer plannedCredits) {
    }

    public record MarksPlanRequest(@Min(1) @Max(12) Integer semester,
                                   @DecimalMin("0") @DecimalMax("10") BigDecimal targetCgpa,
                                   @DecimalMin("0") @DecimalMax("10") BigDecimal targetSgpa,
                                   @Size(max = 20) Map<String, String> chosen) {
    }

    public record MarksNeededRequest(@Min(1) @Max(12) Integer semester, @NotBlank @Size(max = 120) String subjectCode,
                                     @NotBlank @Size(max = 3) String grade) {
    }

    private final GpaService gpa;
    private final MarksService marks;
    private final GradingSchemeService schemes;

    public GpaController(GpaService gpa, MarksService marks, GradingSchemeService schemes) {
        this.gpa = gpa;
        this.marks = marks;
        this.schemes = schemes;
    }

    @GetMapping("/gpa")
    public ApiResponse<GpaService.GpaDto> gpa() {
        return ApiResponse.ok(gpa.gpa(CurrentUser.id()));
    }

    @PostMapping("/gpa/target")
    public ApiResponse<TargetResult> target(@Valid @RequestBody TargetRequest r) {
        return ApiResponse.ok(gpa.target(CurrentUser.id(), r.targetCgpa(), r.nextSemCredits()));
    }

    @PostMapping("/gpa/target-plan")
    public ApiResponse<GpaService.DegreeDto> targetPlan(@Valid @RequestBody TargetPlanRequest r) {
        return ApiResponse.ok(gpa.degreePlan(CurrentUser.id(), r.targetCgpa()));
    }

    @PutMapping("/gpa/settings")
    public ApiResponse<GpaService.SettingsDto> settings(@Valid @RequestBody SettingsRequest r) {
        return ApiResponse.ok(gpa.saveSettings(CurrentUser.id(), r.totalSemesters(), r.plannedCredits()));
    }

    @GetMapping("/marks")
    public ApiResponse<MarksService.MarksDto> marks() {
        return ApiResponse.ok(marks.list(CurrentUser.id()));
    }

    @PostMapping("/gpa/marks-plan")
    public ApiResponse<MarksService.MarksPlanDto> marksPlan(@Valid @RequestBody MarksPlanRequest r) {
        return ApiResponse.ok(marks.plan(CurrentUser.id(), r.semester(), r.targetCgpa(), r.targetSgpa(), r.chosen()));
    }

    @PostMapping("/gpa/marks-needed")
    public ApiResponse<MarksService.NeededDto> marksNeeded(@Valid @RequestBody MarksNeededRequest r) {
        return ApiResponse.ok(marks.needed(CurrentUser.id(), r.semester(), r.subjectCode(), r.grade()));
    }

    @GetMapping("/grading-scheme")
    public ApiResponse<GradingSchemeService.SchemeDto> scheme() {
        return ApiResponse.ok(schemes.get(CurrentUser.id()));
    }

    @PutMapping("/grading-scheme")
    public ApiResponse<GradingSchemeService.SchemeDto> saveScheme(@RequestBody GradingSchemeService.SchemeDto body) {
        return ApiResponse.ok(schemes.save(CurrentUser.id(), body));
    }

    @DeleteMapping("/grading-scheme")
    public ApiResponse<GradingSchemeService.SchemeDto> resetScheme() {
        return ApiResponse.ok(schemes.reset(CurrentUser.id()));
    }

    @GetMapping("/grading-scheme/check")
    public ApiResponse<GradingSchemeService.CheckDto> checkScheme() {
        return ApiResponse.ok(schemes.check(CurrentUser.id()));
    }
}
