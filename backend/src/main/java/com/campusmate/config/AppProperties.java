package com.campusmate.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Our own settings under {@code app.*} in application.yml.
 *
 * @param frontendOrigin the only browser origin allowed by CORS (local Vite dev server or the Render static site)
 * @param zone           time zone for "today" (college time, not server time)
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(String frontendOrigin, String zone) {

    public AppProperties {
        if (frontendOrigin == null || frontendOrigin.endsWith("/")) {
            throw new IllegalStateException("FRONTEND_ORIGIN must be an origin without a trailing slash, e.g. https://campusmate.vercel.app");
        }
        // Anything that is not localhost must be https, so a typo cannot open CORS to plain http.
        if (!frontendOrigin.startsWith("https://") && !frontendOrigin.startsWith("http://localhost")) {
            throw new IllegalStateException("FRONTEND_ORIGIN must start with https:// (or http://localhost for local dev)");
        }
    }
}
