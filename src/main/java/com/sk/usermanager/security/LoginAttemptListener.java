package com.sk.usermanager.security;

import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

/** Feeds login results into {@link LoginAttemptService}. Only the configured account is tracked. */
@Component
class LoginAttemptListener {

    private final LoginAttemptService attempts;
    private final AppSecurityProperties props;

    LoginAttemptListener(LoginAttemptService attempts, AppSecurityProperties props) {
        this.attempts = attempts;
        this.props = props;
    }

    @EventListener
    void onBadCredentials(AuthenticationFailureBadCredentialsEvent event) {
        String username = event.getAuthentication().getName();
        if (props.username().equalsIgnoreCase(username)) {
            attempts.recordFailure(username);
        }
    }

    @EventListener
    void onSuccess(AuthenticationSuccessEvent event) {
        attempts.recordSuccess(event.getAuthentication().getName());
    }
}
