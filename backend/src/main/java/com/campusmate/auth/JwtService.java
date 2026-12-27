package com.campusmate.auth;

import com.campusmate.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/** Issues and checks HS256 tokens. The token's subject is the user id: the only identity the API trusts. */
@Service
public class JwtService {

    /** A kept login ends after this long without using the app. */
    static final Duration KEPT = Duration.ofDays(30);
    /** However often a kept login is renewed, the password is needed again after this long. */
    static final Duration KEPT_AT_MOST = Duration.ofDays(180);

    private static final String VERSION = "ver";
    private static final String REMEMBERED = "rem";
    private static final String START = "start";

    /**
     * What a valid token says.
     *
     * @param version    must equal the user's token_version, else the login was cancelled
     * @param remembered true for "keep me signed in on this device"
     * @param start      when the student last typed their password
     */
    public record Login(long userId, int version, boolean remembered, Instant start) {
    }

    private final SecretKey key;
    private final Duration ttl;
    private final Clock clock;

    public JwtService(JwtProperties props, Clock clock) {
        this.key = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
        this.ttl = Duration.ofHours(props.ttlHours());
        this.clock = clock;
    }

    /** A new login: the student has just typed a password, signed up or opened a guest account. */
    public String issue(long userId, int version, boolean remember) {
        return write(new Login(userId, version, remember, clock.instant()));
    }

    /** A fresh token for a kept login. It keeps the old start and version, so it cannot outlive the 180 days or a cancelled login. */
    public String renew(Login login) {
        if (!login.remembered()) {
            throw new IllegalArgumentException("only kept logins are renewed");
        }
        return write(login);
    }

    private String write(Login login) {
        Instant now = clock.instant();
        Instant end = now.plus(ttl);
        if (login.remembered()) {
            Instant last = login.start().plus(KEPT_AT_MOST);
            end = now.plus(KEPT).isBefore(last) ? now.plus(KEPT) : last;
        }
        return Jwts.builder()
                .subject(Long.toString(login.userId()))
                .claim(VERSION, login.version())
                .claim(REMEMBERED, login.remembered())
                .claim(START, login.start().getEpochSecond())
                .issuedAt(Date.from(now))
                .expiration(Date.from(end))
                .signWith(key)
                .compact();
    }

    /** What a valid, unexpired token says; empty for anything else. The caller still has to compare the version. */
    public Optional<Login> read(String token) {
        try {
            Claims c = Jwts.parser().verifyWith(key).clock(() -> Date.from(clock.instant())).build()
                    .parseSignedClaims(token).getPayload();
            // Tokens made before version 4 of the schema have none of these three: they count as version 0, not kept.
            Integer version = c.get(VERSION, Integer.class);
            Long start = c.get(START, Long.class);
            return Optional.of(new Login(Long.parseLong(c.getSubject()), version == null ? 0 : version,
                    Boolean.TRUE.equals(c.get(REMEMBERED, Boolean.class)),
                    start == null ? c.getIssuedAt().toInstant() : Instant.ofEpochSecond(start)));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
