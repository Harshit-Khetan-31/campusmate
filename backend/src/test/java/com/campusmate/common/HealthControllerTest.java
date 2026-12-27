package com.campusmate.common;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campusmate.auth.JwtService;
import com.campusmate.config.AppProperties;
import com.campusmate.config.JwtProperties;
import com.campusmate.config.SecurityConfig;
import com.campusmate.config.TimeConfig;
import com.campusmate.user.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Web-layer test (no database): health is public, everything else needs a login, CORS only allows our frontend. */
@WebMvcTest(controllers = HealthController.class, properties = {
        "app.frontend-origin=http://localhost:5173", "app.zone=Asia/Kolkata",
        "app.jwt.secret=test-secret-test-secret-test-secret-123", "app.jwt.ttl-hours=1"})
@Import({SecurityConfig.class, JwtService.class, TimeConfig.class})
@EnableConfigurationProperties({AppProperties.class, JwtProperties.class})
class HealthControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtService jwt;

    @MockitoBean
    UserRepository users;

    @Test
    void healthIsPublicAndWrappedInTheEnvelope() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.error").isEmpty());
    }

    @Test
    void protectedEndpointWithoutTokenIs401Envelope() throws Exception {
        mvc.perform(get("/attendance/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    void forgedTokenIsRejected() throws Exception {
        mvc.perform(get("/attendance/summary").header("Authorization", "Bearer not.a.real.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validTokenGetsPastSecurity() throws Exception {
        when(users.findTokenVersion(42L)).thenReturn(Optional.of(3));
        // No controller for this path in this slice, so a valid token reaches routing and gets 404 instead of 401.
        mvc.perform(get("/attendance/summary").header("Authorization", "Bearer " + jwt.issue(42L, 3, false)))
                .andExpect(status().isNotFound());
    }

    @Test
    void cancelledTokenAndDeletedAccountAreRejected() throws Exception {
        String token = "Bearer " + jwt.issue(42L, 3, true);
        when(users.findTokenVersion(42L)).thenReturn(Optional.of(4));
        mvc.perform(get("/attendance/summary").header("Authorization", token)).andExpect(status().isUnauthorized());
        when(users.findTokenVersion(42L)).thenReturn(Optional.empty());
        mvc.perform(get("/attendance/summary").header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @Test
    void onlySignUpLoginAndGuestAreOpenUnderAuth() throws Exception {
        for (String open : new String[]{"/auth/register", "/auth/login", "/auth/demo"}) {
            mvc.perform(post(open)).andExpect(status().isNotFound()); // past security; no controller in this slice
        }
        for (String closed : new String[]{"/auth/renew", "/auth/logout-all", "/auth/anything-new"}) {
            mvc.perform(post(closed)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void healthNeverTouchesTheDatabaseEvenWithAToken() throws Exception {
        mvc.perform(get("/health").header("Authorization", "Bearer " + jwt.issue(42L, 3, false))).andExpect(status().isOk());
        verifyNoInteractions(users);
    }

    @Test
    void corsAllowsOnlyTheFrontendOrigin() throws Exception {
        mvc.perform(options("/health")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        mvc.perform(options("/health")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
}
