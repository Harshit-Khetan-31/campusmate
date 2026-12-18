package com.campusmate.auth;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import com.campusmate.importer.SampleDataService;
import com.campusmate.user.User;
import com.campusmate.user.UserRepository;
import com.campusmate.user.UserService;
import com.campusmate.user.UserService.UserDto;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    public record AuthResult(String token, UserDto user) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final SampleDataService sample;

    public AuthService(UserRepository users, UserService userService, PasswordEncoder encoder, JwtService jwt,
                       SampleDataService sample) {
        this.users = users;
        this.userService = userService;
        this.encoder = encoder;
        this.jwt = jwt;
        this.sample = sample;
    }

    @Transactional
    public AuthResult register(String name, String email, String password) {
        String e = email.trim().toLowerCase(Locale.ROOT);
        if (e.endsWith("@demo.campusmate.local")) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Please use your own email address.");
        }
        if (users.existsByEmailIgnoreCase(e)) {
            throw new CampusMateException(ErrorCode.EMAIL_TAKEN, "That email already has an account. Log in instead.");
        }
        User u = users.save(new User(name.trim(), e, encoder.encode(password)));
        return new AuthResult(jwt.issue(u.getId()), userService.toDto(u));
    }

    @Transactional(readOnly = true)
    public AuthResult login(String email, String password) {
        User u = users.findByEmailIgnoreCase(email.trim())
                .filter(x -> encoder.matches(password, x.getPasswordHash()))
                .orElseThrow(() -> new CampusMateException(ErrorCode.UNAUTHENTICATED, "Email or password is wrong."));
        return new AuthResult(jwt.issue(u.getId()), userService.toDto(u));
    }

    /** One click from the homepage: a fresh private account with the sample data, no sign-up needed. */
    @Transactional
    public AuthResult demo() {
        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        String suffix = HexFormat.of().formatHex(bytes);
        User u = users.save(new User("Guest", "guest-" + suffix.substring(0, 10) + "@demo.campusmate.local", encoder.encode(suffix)));
        sample.loadInto(u.getId());
        return new AuthResult(jwt.issue(u.getId()), userService.toDto(u));
    }
}
