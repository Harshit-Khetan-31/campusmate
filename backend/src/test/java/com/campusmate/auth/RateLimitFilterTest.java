package com.campusmate.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    private final RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), true);
    private final RateLimitFilter.Rule demo = new RateLimitFilter.Rule("/auth/demo", 2, Duration.ofHours(1));

    @Test
    void blocksAfterTheLimitPerIpAndFreesAfterTheWindow() {
        long t = 1_000_000L;
        assertThat(filter.allow(demo, "1.1.1.1", t)).isTrue();
        assertThat(filter.allow(demo, "1.1.1.1", t + 1)).isTrue();
        assertThat(filter.allow(demo, "1.1.1.1", t + 2)).isFalse();
        assertThat(filter.allow(demo, "2.2.2.2", t + 2)).isTrue();
        assertThat(filter.allow(demo, "1.1.1.1", t + Duration.ofHours(1).toMillis() + 5)).isTrue();
    }

    private int send(String uri) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setContextPath("/api");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test
    void anEncodedAddressCountsAsTheSameRoute() throws Exception {
        for (int i = 0; i < 60; i++) {
            assertThat(send(i % 2 == 0 ? "/api/auth/login" : "/api/auth/log%69n")).isEqualTo(200);
        }
        assertThat(send("/api/auth/login")).isEqualTo(429);
        assertThat(send("/api/auth/log%69n")).isEqualTo(429);
        assertThat(send("/api/%61uth/login")).isEqualTo(429);
        assertThat(send("/api/gpa")).isEqualTo(200);
    }
}
