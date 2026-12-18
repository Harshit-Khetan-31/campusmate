package com.campusmate.api;

import java.nio.file.Files;
import java.nio.file.Path;

/** Database tests run only when a database is configured (secrets/.env locally, DATABASE_URL in CI). */
public final class DbAvailable {

    private DbAvailable() {
    }

    public static boolean yes() {
        return System.getenv("DATABASE_URL") != null || Files.exists(Path.of("..", "secrets", ".env"));
    }
}
