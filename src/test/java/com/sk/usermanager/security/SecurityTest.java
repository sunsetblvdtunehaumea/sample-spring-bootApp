package com.sk.usermanager.security;

import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Who may do what. Uses its own MockMvc (no automatic CSRF token, nobody signed in unless a test says so) so the
 * protections themselves are exercised. Page requests send "Accept: text/html" like a browser does.
 */
class SecurityTest extends IntegrationTestBase {

    private static final String NEW_USER_JSON = """
            {"name":"Asha","age":34,"address":"Chennai","salary":100}""";

    @Autowired
    WebApplicationContext context;

    @Autowired
    LoginAttemptService attempts;

    MockMvc secured;

    @BeforeEach
    void buildSecuredMvc() {
        TestSecurityContextHolder.clearContext(); // drop the signed-in user inherited from the base class
        secured = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        attempts.clearAll();
    }

    @AfterEach
    void unlock() {
        attempts.clearAll();
    }

    // ---------- anonymous visitors ----------

    @Test
    void pagesRedirectAnonymousVisitorsToTheLoginPage() throws Exception {
        for (String url : new String[]{"/", "/users", "/users/new", "/users/1/edit", "/external", "/does-not-exist"}) {
            secured.perform(get(url).accept(MediaType.TEXT_HTML))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/login"));
        }
    }

    @Test
    void apiAnswers401WithoutABasicChallengeSoBrowsersNeverPromptOrCacheCredentials() throws Exception {
        for (String url : new String[]{"/api/users", "/api/users/1", "/api/external/rest/country?code=IN",
                "/api/external/soap/country?code=IN"}) {
            secured.perform(get(url))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().doesNotExist("WWW-Authenticate"));
        }
        // a state-changing request with neither a CSRF token nor credentials is refused before login is even checked
        secured.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(NEW_USER_JSON))
                .andExpect(status().isForbidden());
        assertThat(repository.count()).isZero();
    }

    @Test
    void loginPageAndStaticFilesArePublic() throws Exception {
        secured.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in")))
                .andExpect(content().string(not(containsString("Sign out"))));
        secured.perform(get("/css/app.css")).andExpect(status().isOk());
        secured.perform(get("/js/app.js")).andExpect(status().isOk());
        secured.perform(get("/js/external.js")).andExpect(status().isOk());
    }

    // ---------- form login (browsers) ----------

    @Test
    void correctPasswordSignsInAndGoesToTheUserList() throws Exception {
        secured.perform(formLogin("/login").user(TEST_USERNAME).password(TEST_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"))
                .andExpect(authenticated().withUsername(TEST_USERNAME));
    }

    @Test
    void wrongPasswordOrUnknownUserIsRejectedWithTheSameMessage() throws Exception {
        secured.perform(formLogin("/login").user(TEST_USERNAME).password("wrong-password-123"))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
        secured.perform(formLogin("/login").user("nobody").password(TEST_PASSWORD))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
        secured.perform(get("/login").param("error", ""))
                .andExpect(content().string(containsString("Invalid username or password")));
    }

    @Test
    void emptyCredentialsAreRejected() throws Exception {
        secured.perform(formLogin("/login").user("").password(""))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
    }

    @Test
    void afterLoginTheVisitorGoesBackToThePageTheyAskedFor() throws Exception {
        MockHttpSession session = new MockHttpSession();
        secured.perform(get("/users/new").accept(MediaType.TEXT_HTML).session(session)).andExpect(redirectedUrl("/login"));

        secured.perform(post("/login").session(session).with(csrf())
                        .param("username", TEST_USERNAME).param("password", TEST_PASSWORD))
                .andExpect(redirectedUrl("http://localhost/users/new?continue"))
                .andExpect(authenticated());
    }

    @Test
    void signedInVisitorsSeeTheAppAndASignOutButton() throws Exception {
        secured.perform(get("/users").with(user("tester")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign out")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        secured.perform(get("/login").with(user("tester"))).andExpect(redirectedUrl("/users"));
    }

    @Test
    void signingOutEndsTheSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        secured.perform(post("/login").session(session).with(csrf())
                        .param("username", TEST_USERNAME).param("password", TEST_PASSWORD))
                .andExpect(authenticated());
        secured.perform(post("/logout").accept(MediaType.TEXT_HTML).session(session).with(csrf()))
                .andExpect(redirectedUrl("/login?logout"))
                .andExpect(unauthenticated());
        assertThat(session.isInvalid()).isTrue();
        secured.perform(get("/users").accept(MediaType.TEXT_HTML).session(new MockHttpSession()))
                .andExpect(redirectedUrl("/login"));
    }

    // ---------- CSRF ----------

    @Test
    void formPostsFromASignedInSessionNeedACsrfToken() throws Exception {
        secured.perform(post("/users").with(user("tester"))
                        .param("name", "A").param("age", "30").param("address", "x").param("salary", "1"))
                .andExpect(status().isForbidden());
        secured.perform(post("/users").with(user("tester")).with(csrf())
                        .param("name", "A").param("age", "30").param("address", "x").param("salary", "1"))
                .andExpect(status().is3xxRedirection());
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void deleteAndLogoutNeedACsrfToken() throws Exception {
        long id = anyUser().getId();
        secured.perform(post("/users/{id}/delete", id).with(user("tester"))).andExpect(status().isForbidden());
        secured.perform(post("/logout").with(user("tester"))).andExpect(status().isForbidden());
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void apiCallsFromASessionAlsoNeedACsrfToken() throws Exception {
        secured.perform(post("/api/users").with(user("tester")).contentType(MediaType.APPLICATION_JSON)
                        .content(NEW_USER_JSON))
                .andExpect(status().isForbidden());
        assertThat(repository.count()).isZero();
    }

    // ---------- HTTP Basic (scripts, curl) ----------

    @Test
    void apiAcceptsBasicCredentialsWithoutACsrfToken() throws Exception {
        secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, TEST_PASSWORD)))
                .andExpect(status().isOk());
        secured.perform(post("/api/users").with(httpBasic(TEST_USERNAME, TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_USER_JSON))
                .andExpect(status().isCreated());
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void basicWithWrongCredentialsIsRejectedWithoutAChallenge() throws Exception {
        secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, "wrong-password-123")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("WWW-Authenticate"));
        secured.perform(get("/api/users").with(httpBasic("nobody", TEST_PASSWORD)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theCsrfExemptionForBasicDoesNotCoverTheHtmlPages() throws Exception {
        secured.perform(post("/users").with(httpBasic(TEST_USERNAME, TEST_PASSWORD))
                        .param("name", "A").param("age", "30").param("address", "x").param("salary", "1"))
                .andExpect(status().isForbidden());
    }

    // ---------- brute-force lockout ----------

    @Test
    void accountLocksAfterFiveWrongPasswordsEvenForTheCorrectPassword() throws Exception {
        for (int i = 0; i < 5; i++) {
            secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, "wrong-password-" + i)))
                    .andExpect(status().isUnauthorized());
        }
        secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, TEST_PASSWORD)))
                .andExpect(status().isUnauthorized());
        secured.perform(formLogin("/login").user(TEST_USERNAME).password(TEST_PASSWORD))
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void fourWrongPasswordsDoNotLockAndASuccessResetsTheCounter() throws Exception {
        for (int i = 0; i < 4; i++) {
            secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, "wrong-password-" + i)))
                    .andExpect(status().isUnauthorized());
        }
        secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, TEST_PASSWORD))).andExpect(status().isOk());
        for (int i = 0; i < 4; i++) {
            secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, "wrong-password-" + i)))
                    .andExpect(status().isUnauthorized());
        }
        secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, TEST_PASSWORD))).andExpect(status().isOk());
    }

    @Test
    void guessingOtherUsernamesNeverLocksTheRealAccount() throws Exception {
        for (int i = 0; i < 10; i++) {
            secured.perform(get("/api/users").with(httpBasic("nobody" + i, "whatever-password")))
                    .andExpect(status().isUnauthorized());
        }
        secured.perform(get("/api/users").with(httpBasic(TEST_USERNAME, TEST_PASSWORD))).andExpect(status().isOk());
    }

    // ---------- browser hardening ----------

    @Test
    void responsesCarrySecurityHeaders() throws Exception {
        secured.perform(get("/login"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "same-origin"))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'self'")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                .andExpect(header().string("Content-Security-Policy", not(containsString("unsafe-inline"))));
    }

    @Test
    void signedInPagesAreNotCached() throws Exception {
        secured.perform(get("/users").with(user("tester")))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    void passwordIsNeverShownInThePageOrKeptInClearText() throws Exception {
        secured.perform(get("/login"))
                .andExpect(content().string(not(containsString(TEST_PASSWORD))))
                .andExpect(content().string(containsString("type=\"password\"")))
                .andExpect(content().string(containsString("autocomplete=\"current-password\"")));
    }
}
