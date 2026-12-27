package com.campusmate.auth;

import com.campusmate.common.CampusMateException;
import com.campusmate.common.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** The signed-in user's id, taken only from the verified JWT. No endpoint or AI tool ever accepts a user id. */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static long id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Long id)) {
            throw new CampusMateException(ErrorCode.UNAUTHENTICATED, "Please log in.");
        }
        return id;
    }

    /** The verified token's details, for renewing it. */
    static JwtService.Login login() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getDetails() instanceof JwtService.Login login)) {
            throw new CampusMateException(ErrorCode.UNAUTHENTICATED, "Please log in.");
        }
        return login;
    }
}
