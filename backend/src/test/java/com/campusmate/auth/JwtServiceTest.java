package com.campusmate.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusmate.auth.JwtService.Login;
import com.campusmate.config.JwtProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import org.junit.jupiter.api.Test;

/** How long a login lasts, checked with a clock that is moved by hand. */
class JwtServiceTest {

    static final String SECRET = "test-secret-test-secret-test-secret-123";
    static final Instant DAY0 = Instant.parse("2026-12-19T05:30:00Z");

    static JwtService at(Duration later) {
        return new JwtService(new JwtProperties(SECRET, 24), Clock.fixed(DAY0.plus(later), ZoneOffset.UTC));
    }

    static final Duration SECOND = Duration.ofSeconds(1);

    @Test
    void aLoginThatIsNotKeptLasts24Hours() {
        String t = at(Duration.ZERO).issue(7, 2, false);
        assertThat(at(Duration.ofHours(24).minus(SECOND)).read(t)).contains(new Login(7, 2, false, DAY0));
        assertThat(at(Duration.ofHours(24).plus(SECOND)).read(t)).isEmpty();
        assertThatThrownBy(() -> at(Duration.ZERO).renew(new Login(7, 2, false, DAY0))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aKeptLoginLasts30DaysAndRenewingGives30More() {
        String t = at(Duration.ZERO).issue(7, 0, true);
        assertThat(at(Duration.ofDays(30).minus(SECOND)).read(t)).isPresent();
        assertThat(at(Duration.ofDays(30).plus(SECOND)).read(t)).isEmpty();

        JwtService day20 = at(Duration.ofDays(20));
        String renewed = day20.renew(day20.read(t).orElseThrow());
        assertThat(at(Duration.ofDays(50).minus(SECOND)).read(renewed)).contains(new Login(7, 0, true, DAY0));
        assertThat(at(Duration.ofDays(50).plus(SECOND)).read(renewed)).isEmpty();
    }

    @Test
    void renewingEveryDayStillEndsAfter180Days() {
        String t = at(Duration.ZERO).issue(7, 0, true);
        int day = 0;
        while (at(Duration.ofDays(day + 1)).read(t).isPresent()) {
            day++;
            JwtService today = at(Duration.ofDays(day));
            t = today.renew(today.read(t).orElseThrow());
            assertThat(day).isLessThan(181);
        }
        assertThat(at(Duration.ofDays(180).minus(SECOND)).read(t)).isPresent();
        assertThat(at(Duration.ofDays(180).plus(SECOND)).read(t)).isEmpty();
    }

    @Test
    void tokensFromBeforeThisFeatureStillWorkAsVersionZeroNotKept() {
        String old = Jwts.builder().subject("7").issuedAt(Date.from(DAY0)).expiration(Date.from(DAY0.plus(Duration.ofHours(24))))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        assertThat(at(Duration.ofHours(1)).read(old)).contains(new Login(7, 0, false, DAY0));
    }

    @Test
    void aTokenSignedWithAnotherSecretOrNotATokenIsRefused() {
        String other = new JwtService(new JwtProperties("another-secret-another-secret-another-1", 24),
                Clock.fixed(DAY0, ZoneOffset.UTC)).issue(7, 0, true);
        assertThat(at(Duration.ZERO).read(other)).isEmpty();
        assertThat(at(Duration.ZERO).read("")).isEmpty();
        assertThat(at(Duration.ZERO).read("a.b.c")).isEmpty();
    }
}
