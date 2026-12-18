package com.campusmate.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.junit.jupiter.api.Test;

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
}
