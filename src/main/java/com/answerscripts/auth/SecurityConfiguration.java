package com.answerscripts.auth;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import com.answerscripts.exception.ApiErrorResponse;
import com.answerscripts.user.AccountStateFilter;
import com.answerscripts.user.UserAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties(RateLimitProperties.class)
public class SecurityConfiguration {

    @Bean
    RequestRateLimiter requestRateLimiter(RateLimitProperties properties) {
        return new RequestRateLimiter(properties);
    }

    @Bean
    SecurityFilterChain applicationSecurity(
            HttpSecurity http,
            UserAccountService userAccountService,
            RequestRateLimiter requestRateLimiter,
            ObjectMapper objectMapper)
            throws Exception {
        AccessDeniedHandler pageAccessDeniedHandler = new AccessDeniedHandlerImpl();
        return http
                .csrf(csrf -> csrf.ignoringRequestMatchers("/logout"))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/", "/actuator/health").permitAll()
                        .requestMatchers("/api/auth/session").permitAll()
                        .requestMatchers("/csrf").hasAnyRole(
                                "SCANNER", "EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER", "SUPER_ADMIN", "FACULTY")
                        .requestMatchers(HttpMethod.POST, "/api/submission-browser/submissions/*/student-link/**")
                        .hasRole("EXAM_CONTROLLER")
                        .requestMatchers("/roll-call.html")
                        .hasAnyRole("EXAM_CONTROLLER", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/roll-call/**")
                        .hasAnyRole("EXAM_CONTROLLER", "SUPER_ADMIN")
                        .requestMatchers("/api/roll-call/**").denyAll()
                        .requestMatchers("/branch-submissions.html", "/api/branch-submissions/**")
                        .hasRole("BRANCH_EXAM_CONTROLLER")
                        .requestMatchers("/faculty.html", "/api/faculty/**")
                        .hasRole("BRANCH_EXAM_CONTROLLER")
                        .requestMatchers("/browse.html", "/submissions.html", "/api/submission-browser/**")
                        .hasAnyRole("SCANNER", "EXAM_CONTROLLER", "SUPER_ADMIN")
                        .requestMatchers("/upload.html", "/confirm-student.html", "/api/submissions", "/api/submissions/**")
                        .hasRole("SCANNER")
                        .requestMatchers("/question-paper.html", "/api/question-papers", "/api/question-papers/**")
                        .hasAnyRole("EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER")
                        .requestMatchers("/api/exams/*/choice-rules")
                        .hasAnyRole("EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER")
                        .requestMatchers("/api/exams/*/final-marks.csv", "/api/exams/final-marks/**")
                        .hasRole("EXAM_CONTROLLER")
                        .requestMatchers("/api/exams/*/question-papers")
                        .hasAnyRole("EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER")
                        .requestMatchers("/exams.html", "/api/exams", "/api/exams/reference-data",
                                "/api/exams/controller-scope", "/api/exams/subject-offerings", "/api/exams/*")
                        .hasAnyRole("EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER")
                        .requestMatchers("/api/exams/**").hasRole("EXAM_CONTROLLER")
                        .requestMatchers("/api/review-assignments/**").hasRole("EXAM_CONTROLLER")
                        .requestMatchers("/review-result.html")
                        .hasAnyRole("FACULTY", "EXAM_CONTROLLER", "SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/review-results/**").hasRole("EXAM_CONTROLLER")
                        .requestMatchers("/api/review-results/**")
                        .hasAnyRole("FACULTY", "EXAM_CONTROLLER", "SUPER_ADMIN")
                        .requestMatchers("/my-reviews.html", "/my-review.html", "/api/my-reviews", "/api/my-reviews/**")
                        .hasRole("FACULTY")
                        .requestMatchers("/students.html", "/api/students", "/api/students/**")
                        .hasAnyRole("EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER")
                        .requestMatchers(HttpMethod.PUT, "/api/settings/models/*/credential").hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/settings/models/*/credential").hasRole("SUPER_ADMIN")
                        .requestMatchers("/settings.html", "/api/settings", "/api/settings/**")
                        .hasRole("SUPER_ADMIN")
                        .requestMatchers("/api/admin/**").hasRole("SUPER_ADMIN")
                        .requestMatchers("/users.html", "/api/users", "/api/users/**")
                        .hasRole("SUPER_ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/processing/**")
                        .hasRole("EXAM_CONTROLLER")
                        .requestMatchers("/processing.html", "/api/processing", "/api/processing/**")
                        .hasAnyRole("EXAM_CONTROLLER", "SUPER_ADMIN")
                        .requestMatchers("/rubric.html", "/api/rubrics", "/api/rubrics/**")
                        .hasAnyRole("EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER")
                        .requestMatchers(HttpMethod.POST, "/api/transcriptions/**", "/api/marking/**")
                        .hasRole("EXAM_CONTROLLER")
                        .requestMatchers("/transcription.html", "/api/transcriptions", "/api/transcriptions/**")
                        .hasAnyRole("EXAM_CONTROLLER", "SUPER_ADMIN")
                        .requestMatchers("/api/marking/**").hasAnyRole("EXAM_CONTROLLER", "SUPER_ADMIN")
                        .requestMatchers("/change-password.html", "/api/auth/change-password")
                        .authenticated()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(
                                (request, response, exception) -> writeSecurityError(
                                        objectMapper, request, response, HttpStatus.UNAUTHORIZED,
                                        "Authentication is required."),
                                SecurityConfiguration::isApiRequest)
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint("/login"), request -> true)
                        .accessDeniedHandler((request, response, exception) -> {
                            if (isApiRequest(request)) {
                                writeSecurityError(objectMapper, request, response, HttpStatus.FORBIDDEN,
                                        "You do not have permission to perform this action.");
                            } else {
                                pageAccessDeniedHandler.handle(request, response, exception);
                            }
                        }))
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .successHandler((request, response, authentication) -> {
                            userAccountService.recordSuccessfulLogin(authentication.getName());
                            UserAccountService.AccountState account =
                                    userAccountService.accountState(authentication.getName());
                            if (account != null && account.mustChangePassword()) {
                                response.sendRedirect("/app/#/change-password");
                                return;
                            }
                            response.sendRedirect("/app/");
                        })
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessHandler((request, response, authentication) -> {
                            response.setStatus(HttpServletResponse.SC_OK);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            response.getWriter().write("{\"message\":\"Logged out successfully\"}");
                        })
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID"))
                .addFilterAfter(new AccountStateFilter(userAccountService), SecurityContextHolderFilter.class)
                .addFilterBefore(new RateLimitFilter(requestRateLimiter), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    private static boolean isApiRequest(HttpServletRequest request) {
        String requestPath = request.getRequestURI().substring(request.getContextPath().length());
        return requestPath.startsWith("/api/") || requestPath.equals("/csrf");
    }

    private static void writeSecurityError(
            ObjectMapper objectMapper,
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(),
                ApiErrorResponse.of(status, message, request.getRequestURI()));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
