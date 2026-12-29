package com.campusmate.auth;

import com.campusmate.common.ApiError;
import com.campusmate.common.ApiResponse;
import com.campusmate.common.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Small in-memory per-IP limit on the public auth routes, so nobody can fill the free database with demo accounts
 * or hammer logins. One server instance only (fine for the demo); resets on restart.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    record Rule(String route, int max, Duration window) {
    }

    // Per public IP. A whole hostel or college Wi-Fi often shares ONE public IP, so these are sized for a crowd of
    // students, while still stopping a script from filling the free database.
    static final Rule[] RULES = {
            new Rule("/auth/demo", 30, Duration.ofHours(1)),
            new Rule("/auth/register", 30, Duration.ofHours(1)),
            new Rule("/auth/login", 60, Duration.ofMinutes(15)),
            new Rule("/import/photo", 60, Duration.ofHours(1)),
    };
    private static final int MAX_KEYS = 10_000;

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final ObjectMapper json;

    private final boolean enabled;

    public RateLimitFilter(ObjectMapper json, @org.springframework.beans.factory.annotation.Value("${app.rate-limit-enabled:true}") boolean enabled) {
        this.json = json;
        this.enabled = enabled;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Rule rule = enabled && request.getMethod().equals("POST") ? ruleFor(request) : null;
        if (rule != null && !allow(rule, request.getRemoteAddr(), System.currentTimeMillis())) {
            response.setStatus(ErrorCode.RATE_LIMITED.status().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            json.writeValue(response.getOutputStream(), ApiResponse.fail(ApiError.of(ErrorCode.RATE_LIMITED,
                    "Too many tries from your network. Please wait a while and try again.")));
            return;
        }
        chain.doFilter(request, response);
    }

    /** Compares the decoded path, as Spring does when it picks the endpoint: "/auth/log%69n" is a login too. */
    private static Rule ruleFor(HttpServletRequest request) {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        for (Rule r : RULES) {
            if (path.endsWith(r.route())) {
                return r;
            }
        }
        return null;
    }

    /** True and records the hit when the caller is under the limit for this route. */
    boolean allow(Rule rule, String ip, long nowMillis) {
        if (hits.size() > MAX_KEYS) {
            hits.clear();
        }
        Deque<Long> q = hits.computeIfAbsent(rule.route() + "|" + ip, k -> new ArrayDeque<>());
        synchronized (q) {
            long cutoff = nowMillis - rule.window().toMillis();
            while (!q.isEmpty() && q.peekFirst() < cutoff) {
                q.pollFirst();
            }
            if (q.size() >= rule.max()) {
                return false;
            }
            q.addLast(nowMillis);
            return true;
        }
    }
}
