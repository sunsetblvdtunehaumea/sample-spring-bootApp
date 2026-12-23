package com.sk.usermanager.security;

import java.net.http.HttpResponse;

import com.sk.usermanager.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/** The Mac mini deployment: HTTPS front door (Tailscale Serve) and a Secure session cookie. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.security.username=" + SessionCookieTestBase.USER,
        "app.security.password=" + SessionCookieTestBase.PASSWORD,
        "server.servlet.session.cookie.secure=true"})
@Import(TestcontainersConfiguration.class)
class SessionCookieSecureTest extends SessionCookieTestBase {

    @Test
    void sessionCookieIsMarkedSecureHttpOnlyAndSameSiteLax() throws Exception {
        String cookie = sessionCookieHeader(signIn());
        assertThat(cookie).contains("Secure").contains("HttpOnly").contains("SameSite=Lax");
    }

    @Test
    void loginRedirectStaysRelativeBehindTheHttpsProxySoTheBrowserKeepsHttps() throws Exception {
        HttpResponse<String> r = get("/users", "Accept", "text/html",
                "X-Forwarded-Proto", "https", "X-Forwarded-Host", "mini.example.ts.net", "X-Forwarded-Port", "443");
        assertThat(r.statusCode()).isEqualTo(302);
        // never an absolute http:// address (which would drop the browser out of HTTPS)
        assertThat(r.headers().firstValue("Location")).hasValue("/login");
    }

    @Test
    void anonymousApiStillGets401NotARedirectBehindTheProxy() throws Exception {
        HttpResponse<String> r = get("/api/users", "X-Forwarded-Proto", "https", "X-Forwarded-Host", "mini.example.ts.net");
        assertThat(r.statusCode()).isEqualTo(401);
    }
}
