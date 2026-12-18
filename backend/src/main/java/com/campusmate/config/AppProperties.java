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
}
