package com.recapplease.admin;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/** The only place that checks X-Admin-Token. CORS preflights are answered before this filter. */
@Component
class AdminTokenFilter extends OncePerRequestFilter {

    private static final PathPattern ADMIN_PATHS = PathPatternParser.defaultInstance.parse("/api/admin/**");

    private final String token;

    AdminTokenFilter(@Value("${app.admin-token}") String token) {
        this.token = token;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Match the way Spring MVC does, so an encoded URL cannot slip past
        RequestPath path = RequestPath.parse(request.getRequestURI(), request.getContextPath());
        return !ADMIN_PATHS.matches(path.pathWithinApplication());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isValid(request.getHeader("X-Admin-Token"))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"Missing or wrong admin token\"}");
    }

    private boolean isValid(String given) {
        // A blank configured token locks the admin routes instead of opening them
        return given != null && !token.isBlank() && MessageDigest.isEqual(
                given.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
    }
}
