package com.campusmate.auth;

import com.campusmate.auth.AuthService.AuthResult;
import com.campusmate.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    public record RegisterRequest(@NotBlank @Size(max = 100) String name,
                                  @NotBlank @Email @Size(max = 255) String email,
                                  @NotBlank @Size(min = 8, max = 100, message = "must be at least 8 characters") String password,
                                  boolean remember) {
    }

    public record LoginRequest(@NotBlank @Size(max = 255) String email, @NotBlank @Size(max = 100) String password,
                               boolean remember) {
    }

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    public ApiResponse<AuthResult> register(@Valid @RequestBody RegisterRequest r) {
        return ApiResponse.ok(auth.register(r.name(), r.email(), r.password(), r.remember()));
    }

    @PostMapping("/login")
    public ApiResponse<AuthResult> login(@Valid @RequestBody LoginRequest r) {
        return ApiResponse.ok(auth.login(r.email(), r.password(), r.remember()));
    }

    @PostMapping("/demo")
    public ApiResponse<AuthResult> demo() {
        return ApiResponse.ok(auth.demo());
    }

    /** Needs a valid kept login (SecurityConfig). Gives it a fresh 30 days. */
    @PostMapping("/renew")
    public ApiResponse<Map<String, String>> renew() {
        return ApiResponse.ok(Map.of("token", auth.renew(CurrentUser.login())));
    }

    /** Needs a valid login (SecurityConfig). Cancels every login of this student, this one too. */
    @PostMapping("/logout-all")
    public ApiResponse<Map<String, Boolean>> logoutAll() {
        auth.logoutAll(CurrentUser.id());
        return ApiResponse.ok(Map.of("signedOut", true));
    }
}
