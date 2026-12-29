package com.campusmate.user;

import com.campusmate.auth.CurrentUser;
import com.campusmate.common.ApiResponse;
import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.importer.ImportService;
import com.campusmate.importer.SampleDataService;
import com.campusmate.user.UserService.UserDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

    /** clearPercent: leave out (null) when your college has no condonation band. */
    public record SettingsRequest(@Min(50) @Max(100) int thresholdPercent, @Min(51) @Max(100) Integer clearPercent) {
    }

    public record DeleteAccountRequest(@NotBlank @Size(max = 100) String password) {
        /** Records print their fields; the password must never reach a log. */
        @Override
        public String toString() {
            return "DeleteAccountRequest[password=hidden]";
        }
    }

    private final AccountDeletion deletion;
    private final UserService users;
    private final SampleDataService sample;
    private final ImportService imports;

    public MeController(AccountDeletion deletion, UserService users, SampleDataService sample, ImportService imports) {
        this.deletion = deletion;
        this.users = users;
        this.sample = sample;
        this.imports = imports;
    }

    @GetMapping("/me")
    public ApiResponse<UserDto> me() {
        return ApiResponse.ok(users.me(CurrentUser.id()));
    }

    @PatchMapping("/me/settings")
    public ApiResponse<UserDto> settings(@Valid @RequestBody SettingsRequest r) {
        return ApiResponse.ok(users.setRule(CurrentUser.id(), r.thresholdPercent(), r.clearPercent()));
    }

    /** date null = not known any more. */
    public record LastDayRequest(java.time.LocalDate date) {
    }

    @org.springframework.web.bind.annotation.PutMapping("/me/last-working-day")
    public ApiResponse<UserDto> lastWorkingDay(@RequestBody LastDayRequest r) {
        return ApiResponse.ok(users.setLastWorkingDay(CurrentUser.id(), r.date()));
    }

    /** Replaces a guest account's data with the sample data. Real accounts never get it, so their data is safe. */
    @PostMapping("/demo/sample")
    public ApiResponse<Map<String, Map<String, Integer>>> loadSample() {
        long id = CurrentUser.id();
        if (!users.me(id).demo()) {
            throw new CampusMateException(ErrorCode.FORBIDDEN, "Sample data is only for guest accounts. Your account keeps your own data.");
        }
        return ApiResponse.ok(Map.of("imported", sample.loadInto(id)));
    }

    /** Deletes all of the signed-in user's imported data and check-ins. The account and settings stay. */
    @DeleteMapping("/me/data")
    public ApiResponse<Map<String, Boolean>> deleteData() {
        imports.clearAll(CurrentUser.id());
        return ApiResponse.ok(Map.of("deleted", true));
    }

    /** Deletes the signed-in student's account for good. POST because it carries the password in the body. */
    @PostMapping("/me/delete")
    public ApiResponse<Map<String, Boolean>> deleteAccount(@Valid @RequestBody DeleteAccountRequest r) {
        deletion.delete(CurrentUser.id(), r.password());
        return ApiResponse.ok(Map.of("deleted", true));
    }
}
