package com.recapplease.auth;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Logged in users for tests about something else. Real tokens: {@link SecurityApiTest}. */
public final class TestUsers {

    private TestUsers() {
    }

    public static RequestPostProcessor fan() {
        return fan("guest-test");
    }

    public static RequestPostProcessor fan(String subject) {
        return user(subject, Role.FAN);
    }

    public static RequestPostProcessor organizer() {
        return user("organizer", Role.ORGANIZER);
    }

    private static RequestPostProcessor user(String subject, Role role) {
        return jwt().jwt(token -> token.subject(subject)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
