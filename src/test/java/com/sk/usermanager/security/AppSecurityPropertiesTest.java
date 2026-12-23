package com.sk.usermanager.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/** The app must refuse to start without a strong login password. */
class AppSecurityPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(AppSecurityProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void startupFailsWhenNoPasswordIsSet() {
        runner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("APP_PASSWORD");
        });
    }

    @Test
    void startupFailsWhenThePasswordIsBlank() {
        runner.withPropertyValues("app.security.password=   ").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void startupFailsWhenThePasswordIsShorterThan12Characters() {
        runner.withPropertyValues("app.security.password=elevenchars")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("at least 12 characters");
                });
    }

    @Test
    void startupSucceedsWithA12CharacterPasswordAndUsesTheDefaults() {
        runner.withPropertyValues("app.security.password=exactly12chr").run(context -> {
            assertThat(context).hasNotFailed();
            AppSecurityProperties props = context.getBean(AppSecurityProperties.class);
            assertThat(props.username()).isEqualTo("admin");
            assertThat(props.maxFailedAttempts()).isEqualTo(5);
            assertThat(props.lockDuration()).hasMinutes(5);
        });
    }

    @Test
    void blankUsernameIsRejected() {
        runner.withPropertyValues("app.security.password=exactly12chr", "app.security.username= ")
                .run(context -> assertThat(context).hasFailed());
    }
}
