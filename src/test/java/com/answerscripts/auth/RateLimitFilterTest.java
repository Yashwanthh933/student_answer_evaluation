package com.answerscripts.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

class RateLimitFilterTest {

    @Test
    void blocksTheEleventhLoginAttemptFromTheSameAddress() throws Exception {
        RateLimitFilter filter = filter();

        for (int attempt = 0; attempt < 10; attempt++) {
            assertEquals(200, request(filter, "POST", "/login", "192.0.2.10").getStatus());
        }

        MockHttpServletResponse limited = request(filter, "POST", "/login", "192.0.2.10");

        assertEquals(429, limited.getStatus());
        assertTrue(limited.getContentType().startsWith("application/json"));
        assertTrue(limited.getContentAsString().contains("Too many login attempts"));
        assertTrue(Long.parseLong(limited.getHeader("Retry-After")) > 0);
    }

    @Test
    void limitsFacultyImportsAndPasswordResetsSeparatelyPerAuthenticatedUser() throws Exception {
        RateLimitFilter filter = filter();
        for (int request = 0; request < 3; request++) {
            assertEquals(200, request(filter, "POST", "/api/faculty/imports", "192.0.2.10",
                    "branch-controller", "ROLE_BRANCH_EXAM_CONTROLLER").getStatus());
            assertEquals(200, request(filter, "POST", "/api/users/reset-password", "192.0.2.10",
                    "admin", "ROLE_SUPER_ADMIN").getStatus());
        }

        assertEquals(429, request(filter, "POST", "/api/faculty/imports", "192.0.2.10",
                "branch-controller", "ROLE_BRANCH_EXAM_CONTROLLER").getStatus());
        assertEquals(429, request(filter, "POST", "/api/users/reset-password", "192.0.2.10",
                "admin", "ROLE_SUPER_ADMIN").getStatus());
        assertEquals(200, request(filter, "POST", "/api/faculty/imports", "192.0.2.10",
                "another-controller", "ROLE_BRANCH_EXAM_CONTROLLER").getStatus());
    }

    private static RateLimitFilter filter() {
        RateLimitProperties properties = new RateLimitProperties(
                new RateLimitProperties.Login(10, Duration.ofMinutes(15)),
                new RateLimitProperties.Bulk(3, Duration.ofMinutes(1)),
                Duration.ofMinutes(1));
        return new RateLimitFilter(new RequestRateLimiter(properties));
    }

    private static MockHttpServletResponse request(
            RateLimitFilter filter, String method, String path, String remoteAddress, String username, String role)
            throws ServletException, IOException {
        setAuthentication(username, role);
        try {
            return request(filter, method, path, remoteAddress);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static MockHttpServletResponse request(
            RateLimitFilter filter, String method, String path, String remoteAddress)
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.setRemoteAddr(remoteAddress);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private static void setAuthentication(String username, String role) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(username, "password",
                List.of(new SimpleGrantedAuthority(role))));
        SecurityContextHolder.setContext(context);
    }
}
