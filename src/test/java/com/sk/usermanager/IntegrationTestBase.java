package com.sk.usermanager;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.sk.usermanager.user.User;
import com.sk.usermanager.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

/**
 * Whole application + real PostgreSQL (Testcontainers) + WireMock in place of the public REST/SOAP services.
 * All subclasses share one Spring context, one database container and one WireMock server.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestSecurityConfiguration.class})
@WithMockUser(username = "tester") // every request is signed in; SecurityTest signs out on purpose
public abstract class IntegrationTestBase {

    /** Test-only login password (the real one comes from APP_PASSWORD). */
    protected static final String TEST_USERNAME = "admin";
    protected static final String TEST_PASSWORD = "test-only-password-123";

    protected static final WireMockServer wireMock = new WireMockServer(options().dynamicPort());

    static {
        wireMock.start();
    }

    @DynamicPropertySource
    static void externalServices(DynamicPropertyRegistry registry) {
        registry.add("app.security.username", () -> TEST_USERNAME);
        registry.add("app.security.password", () -> TEST_PASSWORD);
        registry.add("external.rest.base-url", () -> wireMock.baseUrl() + "/v2");
        registry.add("external.soap.uri", () -> wireMock.baseUrl() + "/soap");
        // short timeouts so the "slow server" tests stay fast
        registry.add("external.rest.read-timeout", () -> "1s");
        registry.add("external.soap.read-timeout", () -> "1s");
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected UserRepository repository;

    @BeforeEach
    void cleanState() {
        wireMock.resetAll();
        repository.deleteAll();
    }

    protected User aUser(String name, int age, String address, String salary) {
        return repository.save(new User(name, age, address, new BigDecimal(salary)));
    }

    protected User anyUser() {
        return aUser("Asha Raman", 34, "12 MG Road, Chennai", "72500.00");
    }
}
