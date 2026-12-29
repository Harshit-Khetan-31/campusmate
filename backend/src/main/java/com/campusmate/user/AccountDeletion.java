package com.campusmate.user;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Deletes a whole account after the password is typed again: logins last 30 days, so an unlocked phone alone must not be enough.
 * Tries here are counted per account, not per network. (Login has its own limit, per network: see RateLimitFilter.)
 * In memory (one server instance); a restart resets the count.
 */
@Service
public class AccountDeletion {

    static final int MAX_TRIES = 10;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_ACCOUNTS = 10_000;

    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final Map<Long, Deque<Instant>> tries = new ConcurrentHashMap<>();

    public AccountDeletion(UserRepository users, UserService userService, PasswordEncoder encoder, Clock clock) {
        this.users = users;
        this.userService = userService;
        this.encoder = encoder;
        this.clock = clock;
    }

    /** No transaction around this: checking a password is slow and must not hold a database connection. */
    public void delete(long userId, String password) {
        User u = userService.get(userId);
        if (u.isDemo()) {
            throw new CampusMateException(ErrorCode.FORBIDDEN, "Guest accounts are removed on their own after 24 hours.");
        }
        countTry(userId);
        if (!encoder.matches(password, u.getPasswordHash())) {
            // Not 401: the login is fine, and the website signs a student out on 401.
            throw new CampusMateException(ErrorCode.VALIDATION_FAILED, "That password is not right. Nothing was deleted.");
        }
        users.deleteAccount(userId);
    }

    /** Counted before the password check, so parallel requests cannot slip past the limit. */
    private void countTry(long userId) {
        Instant now = clock.instant();
        if (tries.size() > MAX_ACCOUNTS) {
            tries.values().removeIf(q -> {
                synchronized (q) {
                    return q.isEmpty() || q.peekLast().isBefore(now.minus(WINDOW));
                }
            });
        }
        Deque<Instant> q = tries.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst().isBefore(now.minus(WINDOW))) {
                q.pollFirst();
            }
            if (q.size() >= MAX_TRIES) {
                throw new CampusMateException(ErrorCode.RATE_LIMITED, "Too many tries. Please wait 15 minutes and try again.");
            }
            q.addLast(now);
        }
    }
}
