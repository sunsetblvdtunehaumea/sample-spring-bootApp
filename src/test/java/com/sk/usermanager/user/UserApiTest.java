package com.sk.usermanager.user;

import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserApiTest extends IntegrationTestBase {

    private static final String VALID = """
            {"name":"Asha Raman","age":34,"address":"12 MG Road, Chennai","salary":72500}""";

    @Test
    void a1_createValidReturns201WithLocationAndId() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/users/")))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.salary").value(72500.00));
    }

    @Test
    void a2_createInvalidReturns400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","age":200,"address":"x","salary":-1}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").value("Name is required"))
                .andExpect(jsonPath("$.errors.age").value("Age must be between 0 and 150"))
                .andExpect(jsonPath("$.errors.salary").value("Salary must not be negative"))
                .andExpect(jsonPath("$.errors.address").doesNotExist());
    }

    @Test
    void a3_getExistingReturnsUser() throws Exception {
        User user = anyUser();
        mvc.perform(get("/api/users/{id}", user.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Asha Raman"))
                .andExpect(jsonPath("$.age").value(34));
    }

    @Test
    void a4_getMissingReturns404() throws Exception {
        mvc.perform(get("/api/users/{id}", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User 999999 not found"));
    }

    @Test
    void a5_listSupportsSearchAndPaging() throws Exception {
        aUser("Asha Raman", 34, "x", "1.00");
        aUser("John Smith", 45, "y", "2.00");

        mvc.perform(get("/api/users").param("search", "ash"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Asha Raman"));

        mvc.perform(get("/api/users").param("size", "1").param("sort", "name").param("dir", "desc"))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].name").value("John Smith"));
    }

    @Test
    void a5b_unknownSortFieldFallsBackToName() throws Exception {
        anyUser();
        mvc.perform(get("/api/users").param("sort", "password; drop table users"))
                .andExpect(status().isOk());
    }

    @Test
    void a6_updateValidReturnsUpdatedValues() throws Exception {
        User user = anyUser();
        mvc.perform(put("/api/users/{id}", user.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Asha R","age":35,"address":"Chennai","salary":80000.5}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Asha R"))
                .andExpect(jsonPath("$.salary").value(80000.50));
    }

    @Test
    void a7_updateMissingReturns404() throws Exception {
        mvc.perform(put("/api/users/{id}", 999999).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isNotFound());
    }

    @Test
    void a8_deleteThenGetReturns204ThenNotFound() throws Exception {
        User user = anyUser();
        mvc.perform(delete("/api/users/{id}", user.getId())).andExpect(status().isNoContent());
        mvc.perform(get("/api/users/{id}", user.getId())).andExpect(status().isNotFound());
    }

    @Test
    void a9_malformedJsonReturns400WithoutStackTrace() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content("{bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request"))
                .andExpect(content().string(not(containsString("Exception"))));
    }

    @Test
    void createdLocationPointsAtTheNewUser() throws Exception {
        String location = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andReturn().getResponse().getHeader("Location");
        mvc.perform(get(location)).andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(location).matches(".*/api/users/\\d+");
    }
}
