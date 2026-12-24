package com.answerscripts.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

final class RateLimitFilter extends OncePerRequestFilter {

    private final RequestRateLimiter rateLimiter;

    RateLimitFilter(RequestRateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        RequestRateLimiter.Decision decision = null;
        String message = null;

        if (HttpMethod.POST.matches(request.getMethod()) && request.getServletPath().equals("/login")) {
            decision = rateLimiter.login(request.getRemoteAddr());
            message = "Too many login attempts. Try again later.";
        } else if (HttpMethod.POST.matches(request.getMethod())
                && request.getServletPath().equals("/api/faculty/imports")
                && hasRole("ROLE_BRANCH_EXAM_CONTROLLER")) {
            decision = rateLimiter.bulk("faculty-import", currentUsername());
            message = "Too many faculty imports. Try again later.";
        } else if (HttpMethod.POST.matches(request.getMethod())
                && request.getServletPath().equals("/api/users/reset-password")
                && hasRole("ROLE_SUPER_ADMIN")) {
            decision = rateLimiter.bulk("password-reset", currentUsername());
            message = "Too many password resets. Try again later.";
        }

        if (decision == null || decision.allowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"detail\":\"" + message + "\"}");
    }

    private static boolean hasRole(String role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(authority -> authority.getAuthority().equals(role));
    }

    private static String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
