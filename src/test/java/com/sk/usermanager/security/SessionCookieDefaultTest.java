package com.sk.usermanager.security;

import java.net.http.HttpResponse;

import com.sk.usermanager.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** Default settings (local development over http://localhost). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.security.username=" + SessionCookieTestBase.USER,
        "app.security.password=" + SessionCookieTestBase.PASSWORD})
@Import(TestcontainersConfiguration.class)
class SessionCookieDefaultTest extends SessionCookieTestBase {

    @Test
    void sessionCookieIsHttpOnlyAndSameSiteLaxButNotSecureSoLocalHttpStillWorks() throws Exception {
        String cookie = sessionCookieHeader(signIn());
        assertThat(cookie).contains("HttpOnly").contains("SameSite=Lax").doesNotContain("Secure");
    }

    @Test
    void sessionIdChangesAtLogin() throws Exception {
        String before = get("/login").headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
        String after = sessionCookieHeader(signIn()).split(";", 2)[0];
        assertThat(after).isNotEqualTo(before);
    }

    @Test
    void loginRedirectIsRelativeSoItWorksUnderAnyAddress() throws Exception {
        HttpResponse<String> r = get("/users", "Accept", "text/html");
        assertThat(r.statusCode()).isEqualTo(302);
        assertThat(r.headers().firstValue("Location")).hasValue("/login");
    }
}
