package com.answerscripts.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

class DevelopmentUserBootstrapProfileTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(BootstrapTestConfiguration.class);

    @Test
    void demoBootstrapIsAbsentByDefault() {
        contextRunner.run(context -> assertEquals(0, context.getBeansOfType(DevelopmentUserBootstrap.class).size()));
    }

    @Test
    void demoBootstrapIsEnabledOnlyForDevelopmentProfiles() {
        for (String profile : new String[] {"dev", "local"}) {
            contextRunner.withPropertyValues("spring.profiles.active=" + profile).run(context ->
                    assertEquals(1, context.getBeansOfType(DevelopmentUserBootstrap.class).size()));
        }
    }

    @Configuration(proxyBeanMethods = false)
    @Import(DevelopmentUserBootstrap.class)
    static class BootstrapTestConfiguration {
        @Bean
        JdbcTemplate jdbcTemplate() {
            return mock(JdbcTemplate.class);
        }

        @Bean
        PasswordEncoder passwordEncoder() {
            return mock(PasswordEncoder.class);
        }
    }
}
