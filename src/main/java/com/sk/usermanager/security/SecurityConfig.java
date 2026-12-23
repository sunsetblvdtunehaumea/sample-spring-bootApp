package com.sk.usermanager.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.time.Clock;

/**
 * Everything except the login page and static files needs a login.
 * <ul>
 *   <li>Browsers: form login at /login, a session cookie, CSRF protection on every state-changing request.</li>
 *   <li>API clients (curl, scripts): HTTP Basic on /api/**. CSRF is skipped only for requests that carry a Basic
 *       Authorization header; there is no WWW-Authenticate challenge, so a browser never prompts for or caches
 *       Basic credentials and cannot be tricked into sending them.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

    /** A request to /api/** that authenticates itself with an Authorization: Basic header. */
    static final RequestMatcher BASIC_API_REQUEST = (HttpServletRequest request) -> {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        String header = request.getHeader("Authorization");
        return path.startsWith("/api/") && header != null && header.regionMatches(true, 0, "Basic ", 0, 6);
    };

    private static final RequestMatcher API = request ->
            request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/");

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) {
        HttpStatusEntryPoint unauthorized = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/css/**", "/js/**", "/error").permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/users")
                        .failureUrl("/login?error")
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID"))
                .httpBasic(basic -> basic.authenticationEntryPoint(unauthorized))
                .exceptionHandling(ex -> ex.defaultAuthenticationEntryPointFor(unauthorized, API))
                .csrf(csrf -> csrf.ignoringRequestMatchers(BASIC_API_REQUEST))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; "
                                        + "form-action 'self'; frame-ancestors 'none'; base-uri 'self'"))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN)))
                .requestCache(Customizer.withDefaults());
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder(); // BCrypt
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** The single configured account. The password is hashed once at startup and never kept in clear text. */
    @Bean
    UserDetailsService userDetailsService(AppSecurityProperties props, PasswordEncoder encoder,
                                          LoginAttemptService attempts) {
        String hash = encoder.encode(props.password());
        return username -> {
            if (username == null || !props.username().equalsIgnoreCase(username)) {
                throw new UsernameNotFoundException("Unknown user");
            }
            return User.withUsername(props.username())
                    .password(hash)
                    .roles("USER")
                    .accountLocked(attempts.isLocked(props.username()))
                    .build();
        };
    }
}
