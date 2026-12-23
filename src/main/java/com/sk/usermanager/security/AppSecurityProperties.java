package com.sk.usermanager.security;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Login settings (application.yml, prefix "app.security").
 * There is deliberately no default password: the app refuses to start until APP_PASSWORD is set to a long one.
 */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record AppSecurityProperties(
        @DefaultValue("admin")
        @NotBlank(message = "app.security.username must not be blank")
        String username,

        @NotBlank(message = "Set the APP_PASSWORD environment variable (or app.security.password) to a password of at least 12 characters")
        @Size(min = 12, message = "The login password (APP_PASSWORD) must be at least 12 characters long")
        String password,

        /** Consecutive wrong passwords before the account is locked. */
        @DefaultValue("5")
        @Min(1)
        int maxFailedAttempts,

        /** How long the account stays locked after the last wrong password. */
        @DefaultValue("5m")
        @NotNull
        Duration lockDuration
) {
}
