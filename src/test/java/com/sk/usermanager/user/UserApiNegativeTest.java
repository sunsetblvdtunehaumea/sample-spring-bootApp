package com.sk.usermanager.user;

import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Negative and edge cases for /api/users. */
class UserApiNegativeTest extends IntegrationTestBase {

    private static String json(String name, String age, String address, String salary) {
        return "{\"name\":" + name + ",\"age\":" + age + ",\"address\":" + address + ",\"salary\":" + salary + "}";
    }

    private static final String VALID = json("\"Asha\"", "34", "\"Chennai\"", "100");

    @Test
    void updateWithInvalidBodyReturns400AndKeepsOldValues() throws Exception {
        User user = anyUser();
        mvc.perform(put("/api/users/{id}", user.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("\"\"", "-5", "\"x\"", "1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").value("Name is required"))
                .andExpect(jsonPath("$.errors.age").value("Age must be between 0 and 150"));
        assertThat(repository.findById(user.getId()).orElseThrow().getName()).isEqualTo("Asha Raman");
    }

    @Test
    void deleteMissingUserReturns404() throws Exception {
        mvc.perform(delete("/api/users/{id}", 999999)).andExpect(status().isNotFound());
    }

    @Test
    void nonNumericIdReturns400() throws Exception {
        mvc.perform(get("/api/users/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request"));
    }

    @Test
    void nonNumericPageParameterReturns400() throws Exception {
        mvc.perform(get("/api/users").param("page", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    void stringInNumericFieldsReturns400() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("\"A\"", "\"abc\"", "\"x\"", "1")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("\"A\"", "30", "\"x\"", "\"lots\"")))
                .andExpect(status().isBadRequest());
        assertThat(repository.count()).isZero();
    }

    @Test
    void salaryWithTooManyDigitsReturns400NotADatabaseError() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("\"A\"", "30", "\"x\"", "12345678901.00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.salary").exists());
        assertThat(repository.count()).isZero();
    }

    @Test
    void largestAllowedSalaryIsAccepted() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("\"A\"", "30", "\"x\"", "9999999999.99")))
                .andExpect(status().isCreated());
    }

    @Test
    void nameLengthBoundaryIs100() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("\"" + "a".repeat(100) + "\"", "30", "\"x\"", "1")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("\"" + "a".repeat(101) + "\"", "30", "\"x\"", "1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists());
    }

    @Test
    void missingFieldsAndEmptyBodyAreRejected() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.age").exists())
                .andExpect(jsonPath("$.errors.address").exists())
                .andExpect(jsonPath("$.errors.salary").exists());
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void wrongContentTypeAndMethodAreRejected() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.TEXT_PLAIN).content(VALID))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(patch("/api/users/1")).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void searchTreatsPercentAndUnderscoreAsPlainCharacters() throws Exception {
        aUser("100% Pure", 30, "x", "1.00");
        aUser("Asha", 30, "x", "1.00");
        aUser("a_b", 30, "x", "1.00");
        aUser("axb", 30, "x", "1.00");

        mvc.perform(get("/api/users").param("search", "%"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("100% Pure"));
        mvc.perform(get("/api/users").param("search", "a_b"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("a_b"));
    }

    @Test
    void sqlInjectionStyleSearchIsHarmless() throws Exception {
        anyUser();
        mvc.perform(get("/api/users").param("search", "'; DROP TABLE users; --"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void oddPagingParametersAreClamped() throws Exception {
        anyUser();
        mvc.perform(get("/api/users").param("page", "-3").param("size", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1));
        mvc.perform(get("/api/users").param("size", "100000").param("dir", "sideways"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
        mvc.perform(get("/api/users").param("page", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void unicodeAndLeadingTrailingSpacesAreHandled() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(json("\"  José Müller 李伟  \"", "30", "\"  Calle Ñandú 5  \"", "1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("José Müller 李伟"))
                .andExpect(jsonPath("$.address").value("Calle Ñandú 5"));
    }
}
