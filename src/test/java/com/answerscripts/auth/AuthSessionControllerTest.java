package com.answerscripts.auth;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.answerscripts.user.UserAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AuthSessionController.class)
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class AuthSessionControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private UserAccountService userAccountService;

    @Test
    void returnsTheSignedInBranchControllerContext() throws Exception {
        when(userAccountService.sessionAccount("branch-controller")).thenReturn(
                new UserAccountService.SessionAccount(
                        "branch-controller", "Branch Controller", "BRANCH_EXAM_CONTROLLER", "CSE", true, false));

        mockMvc.perform(get("/api/auth/session").with(user("branch-controller").roles("BRANCH_EXAM_CONTROLLER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("branch-controller"))
                .andExpect(jsonPath("$.displayName").value("Branch Controller"))
                .andExpect(jsonPath("$.role").value("BRANCH_EXAM_CONTROLLER"))
                .andExpect(jsonPath("$.branchScope").value("CSE"))
                .andExpect(jsonPath("$.mustChangePassword").value(false));
    }

    @Test
    void returnsNullBranchForGlobalRoles() throws Exception {
        when(userAccountService.sessionAccount("admin")).thenReturn(
                new UserAccountService.SessionAccount("admin", "Admin", "SUPER_ADMIN", null, true, false));

        mockMvc.perform(get("/api/auth/session").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.branchScope").doesNotExist());
    }

    @Test
    void reportsAnUnauthenticatedSessionAsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/auth/session"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void apiRequestsReturnUnauthorizedInsteadOfTheHtmlLoginPage() throws Exception {
        mockMvc.perform(get("/api/settings"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.statusCode").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication is required."))
                .andExpect(jsonPath("$.path").value("/api/settings"));
    }

    @Test
    void logoutReturnsJsonWithoutRedirectingToTheLoginPage() throws Exception {
        mockMvc.perform(post("/logout").with(user("branch-controller").roles("BRANCH_EXAM_CONTROLLER")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("Logged out successfully"));
    }
}
