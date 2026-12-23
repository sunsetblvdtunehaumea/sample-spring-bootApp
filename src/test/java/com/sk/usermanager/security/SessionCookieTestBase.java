package com.sk.usermanager.security;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Talks to the app over a real HTTP connection (embedded Tomcat on a random port), because MockMvc never
 * produces the real session cookie or sees proxy headers. Subclasses choose the cookie setting.
 */
abstract class SessionCookieTestBase {

    static final String USER = "tester";
    static final String PASSWORD = "cookie-test-password-1";

    @LocalServerPort
    int port;

    final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    String base() {
        return "http://localhost:" + port;
    }

    HttpResponse<String> get(String path, String... headers) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path)).GET();
        if (headers.length > 0) b.headers(headers);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Signs in with the real form flow and returns every Set-Cookie header of the login response. */
    List<String> signIn() throws IOException, InterruptedException {
        HttpResponse<String> loginPage = get("/login");
        String sessionCookie = loginPage.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
        Matcher m = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(loginPage.body());
        if (!m.find()) throw new IllegalStateException("no CSRF token on the login page");

        String form = "username=" + USER + "&password=" + PASSWORD + "&_csrf=" + m.group(1);
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(base() + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", sessionCookie)
                .header("Accept", "text/html")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 302 || !response.headers().firstValue("Location").orElse("").endsWith("/users")) {
            throw new IllegalStateException("sign-in did not succeed: " + response.statusCode());
        }
        return response.headers().allValues("Set-Cookie");
    }

    static String sessionCookieHeader(List<String> setCookies) {
        return setCookies.stream().filter(c -> c.startsWith("JSESSIONID=")).findFirst().orElseThrow();
    }
}
