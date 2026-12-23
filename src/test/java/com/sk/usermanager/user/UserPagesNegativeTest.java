package com.sk.usermanager.user;

import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Negative and edge cases for the HTML pages. */
class UserPagesNegativeTest extends IntegrationTestBase {

    @Test
    void invalidEditStaysAnEditAndDoesNotCreateANewUser() throws Exception {
        User user = anyUser();

        mvc.perform(post("/users/{id}", user.getId()).param("name", "").param("age", "34")
                        .param("address", "Chennai").param("salary", "100"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Name is required")))
                .andExpect(content().string(containsString("<h1>Edit user</h1>")))
                .andExpect(content().string(containsString("action=\"/users/" + user.getId() + "\"")));

        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.findById(user.getId()).orElseThrow().getName()).isEqualTo("Asha Raman");
    }

    @Test
    void updatingMissingUserReturns404() throws Exception {
        mvc.perform(post("/users/{id}", 999999).param("name", "A").param("age", "30")
                        .param("address", "x").param("salary", "1"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingMissingUserReturns404() throws Exception {
        mvc.perform(post("/users/{id}/delete", 999999)).andExpect(status().isNotFound());
    }

    @Test
    void lettersInNumberFieldsShowAReadableErrorAndSaveNothing() throws Exception {
        mvc.perform(post("/users").param("name", "A").param("age", "abc")
                        .param("address", "x").param("salary", "lots"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Age must be a whole number")))
                .andExpect(content().string(containsString("Salary must be a number")))
                .andExpect(content().string(not(containsString("Failed to convert"))));
        assertThat(repository.count()).isZero();
    }

    @Test
    void whitespaceOnlyNameAndAddressAreRejected() throws Exception {
        mvc.perform(post("/users").param("name", "   ").param("age", "30")
                        .param("address", "  ").param("salary", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Name is required")))
                .andExpect(content().string(containsString("Address is required")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void tooLongNameAndHugeSalaryShowErrors() throws Exception {
        mvc.perform(post("/users").param("name", "a".repeat(101)).param("age", "30")
                        .param("address", "x").param("salary", "12345678901"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Name must be at most 100 characters")))
                .andExpect(content().string(containsString("Salary must have at most 10 digits and 2 decimals")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void negativeSalaryAndAgeShowErrors() throws Exception {
        mvc.perform(post("/users").param("name", "A").param("age", "-1")
                        .param("address", "x").param("salary", "-5"))
                .andExpect(content().string(containsString("Age must be between 0 and 150")))
                .andExpect(content().string(containsString("Salary must not be negative")));
    }

    @Test
    void htmlInAddressAndEditFormValuesIsEscaped() throws Exception {
        User user = aUser("A", 30, "\"><script>alert(1)</script>", "1.00");

        mvc.perform(get("/users"))
                .andExpect(content().string(not(containsString("<script>alert(1)"))));
        mvc.perform(get("/users/{id}/edit", user.getId()))
                .andExpect(content().string(not(containsString("<script>alert(1)"))))
                .andExpect(content().string(containsString("&lt;script&gt;")));
    }

    @Test
    void searchTextIsEscapedWhenEchoedBack() throws Exception {
        mvc.perform(get("/users").param("search", "\"><script>alert(1)</script>"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>alert(1)"))));
    }

    @Test
    void badPagingAndSortParametersOnThePage() throws Exception {
        anyUser();
        mvc.perform(get("/users").param("page", "abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/users").param("page", "99")).andExpect(status().isOk());
        mvc.perform(get("/users").param("sort", "nonsense").param("dir", "sideways"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Asha Raman")));
    }

    @Test
    void unknownUrlReturns404() throws Exception {
        mvc.perform(get("/does-not-exist")).andExpect(status().isNotFound());
    }
}
