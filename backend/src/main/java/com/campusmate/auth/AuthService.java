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
    /** A real BCrypt hash of a throwaway string, used only to keep login timing equal for unknown emails. */
    private final String dummyHash;

    public AuthService(UserRepository users, UserService userService, PasswordEncoder encoder, JwtService jwt,
                       SampleDataService sample) {
        this.users = users;
        this.userService = userService;
        this.encoder = encoder;
        this.jwt = jwt;
        this.sample = sample;
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    @Transactional
    public AuthResult register(String name, String email, String password, boolean remember) {
        String e = email.trim().toLowerCase(Locale.ROOT);
        if (e.endsWith("@demo.campusmate.local")) {
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "Please use your own email address.");
        }
        if (users.existsByEmailIgnoreCase(e)) {
            throw new CampusMateException(ErrorCode.EMAIL_TAKEN, "That email already has an account. Log in instead.");
        }
        User u = users.save(new User(name.trim(), e, encoder.encode(password)));
        return new AuthResult(jwt.issue(u.getId(), u.getTokenVersion(), remember), userService.toDto(u));
    }

    @Transactional(readOnly = true)
    public AuthResult login(String email, String password, boolean remember) {
        User found = users.findByEmailIgnoreCase(email.trim()).orElse(null);
        // Always run one BCrypt check so unknown emails take as long as wrong passwords.
        boolean ok = encoder.matches(password, found == null ? dummyHash : found.getPasswordHash());
        if (found == null || !ok || found.isDemo()) {
            throw new CampusMateException(ErrorCode.UNAUTHENTICATED, "Email or password is wrong.");
        }
        User u = found;
        return new AuthResult(jwt.issue(u.getId(), u.getTokenVersion(), remember), userService.toDto(u));
    }

    /** One click from the homepage: a fresh private account with the sample data, no sign-up needed. */
    @Transactional
    public AuthResult demo() {
        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        String suffix = HexFormat.of().formatHex(bytes);
        // The password is random and never shown to anyone: guests only ever get in through this one-click route.
        byte[] pw = new byte[24];
        RANDOM.nextBytes(pw);
        User u = users.save(new User("Guest", "guest-" + suffix + "@demo.campusmate.local",
                encoder.encode(HexFormat.of().formatHex(pw))));
        sample.loadInto(u.getId());
        // Never kept: guest accounts are deleted after 24 hours.
        return new AuthResult(jwt.issue(u.getId(), u.getTokenVersion(), false), userService.toDto(u));
    }

    public String renew(JwtService.Login login) {
        if (!login.remembered()) {
            throw new CampusMateException(ErrorCode.FORBIDDEN, "This login is not kept on the device, so it is not renewed.");
        }
        return jwt.renew(login);
    }

    @Transactional
    public void logoutAll(long userId) {
        users.raiseTokenVersion(userId);
    }
}
