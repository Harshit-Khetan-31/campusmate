package com.campusmate.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class AccountDeletionTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserService userService = mock(UserService.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final Clock clock = mock(Clock.class);
    private final AccountDeletion deletion = new AccountDeletion(users, userService, encoder, clock);
    private final Instant start = Instant.parse("2026-12-29T10:00:00Z");

    @BeforeEach
    void students() {
        when(clock.instant()).thenReturn(start);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(userService.get(1L)).thenReturn(new User("A", "a@example.com", "hash"));
        when(userService.get(2L)).thenReturn(new User("B", "b@example.com", "hash"));
        when(encoder.matches("right", "hash")).thenReturn(true);
    }

    private ErrorCode refused(long id, String password) {
        return catchThrowableOfType(CampusMateException.class, () -> deletion.delete(id, password)).code();
    }

    @Test
    void theRightPasswordDeletesOnlyThatAccount() {
        deletion.delete(1L, "right");
        verify(users).deleteAccount(1L);
        verify(users, never()).deleteAccount(2L);
    }

    @Test
    void afterTenWrongTriesEvenTheRightPasswordWaitsButOnlyForThatAccount() {
        for (int i = 0; i < AccountDeletion.MAX_TRIES; i++) {
            assertThat(refused(1L, "wrong")).isEqualTo(ErrorCode.VALIDATION_FAILED);
        }
        assertThat(refused(1L, "right")).isEqualTo(ErrorCode.RATE_LIMITED);
        verify(users, never()).deleteAccount(anyLong());
        deletion.delete(2L, "right");
        verify(users).deleteAccount(2L);

        when(clock.instant()).thenReturn(start.plus(AccountDeletion.WINDOW).plusSeconds(1));
        deletion.delete(1L, "right");
        verify(users).deleteAccount(1L);
    }

    @Test
    void thePasswordIsNotPrinted() {
        assertThat(new MeController.DeleteAccountRequest("my-secret").toString()).doesNotContain("my-secret");
    }
}
