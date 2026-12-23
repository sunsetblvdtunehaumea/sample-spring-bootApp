package com.sk.usermanager.user;

import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class UserPagesTest extends IntegrationTestBase {

    @Test
    void p1_listShowsRowsWithTwoDecimalSalary() throws Exception {
        anyUser();
        mvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Asha Raman")))
                .andExpect(content().string(containsString("12 MG Road, Chennai")))
                .andExpect(content().string(containsString("72,500.00")))
                .andExpect(content().string(containsString("Showing 1–1 of 1")));
    }

    @Test
    void p2_emptyListShowsFriendlyMessage() throws Exception {
        mvc.perform(get("/users"))
                .andExpect(content().string(containsString("No users yet. Add the first one.")));
    }

    @Test
    void p2b_searchWithNoMatchSaysSo() throws Exception {
        anyUser();
        mvc.perform(get("/users").param("search", "zzz"))
                .andExpect(content().string(containsString("No users match your search.")));
    }

    @Test
    void p3_newFormIsEmpty() throws Exception {
        mvc.perform(get("/users/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("users/form"))
                .andExpect(content().string(containsString("<h1>Add user</h1>")))
                .andExpect(content().string(containsString("name=\"name\"")));
    }

    @Test
    void p4_editFormIsPrefilled() throws Exception {
        User user = anyUser();
        mvc.perform(get("/users/{id}/edit", user.getId()))
                .andExpect(content().string(containsString("<h1>Edit user</h1>")))
                .andExpect(content().string(containsString("value=\"Asha Raman\"")))
                .andExpect(content().string(containsString("value=\"34\"")))
                .andExpect(content().string(containsString("value=\"72500.00\"")));
    }

    @Test
    void p4b_editMissingUserReturns404() throws Exception {
        mvc.perform(get("/users/{id}/edit", 999999)).andExpect(status().isNotFound());
    }

    @Test
    void p5_validSubmitRedirectsWithMessageAndSaves() throws Exception {
        mvc.perform(post("/users").param("name", "Li Wei").param("age", "29")
                        .param("address", "8 Nanjing Rd").param("salary", "61250.5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attribute("message", "User saved"));
        assertThat(repository.findAll()).extracting(User::getName).containsExactly("Li Wei");
    }

    @Test
    void p6_invalidSubmitRerendersFormWithErrorsAndSavesNothing() throws Exception {
        mvc.perform(post("/users").param("name", "Li Wei").param("age", "200")
                        .param("address", "8 Nanjing Rd").param("salary", "10"))
                .andExpect(status().isOk())
                .andExpect(view().name("users/form"))
                .andExpect(content().string(containsString("Age must be between 0 and 150")))
                .andExpect(content().string(containsString("has-error")))
                .andExpect(content().string(containsString("value=\"Li Wei\"")));
        assertThat(repository.count()).isZero();
    }

    @Test
    void p6b_updateThroughFormChangesTheUser() throws Exception {
        User user = anyUser();
        mvc.perform(post("/users/{id}", user.getId()).param("name", "Asha R").param("age", "35")
                        .param("address", "Chennai").param("salary", "80000"))
                .andExpect(redirectedUrl("/users"));
        assertThat(repository.findById(user.getId()).orElseThrow().getName()).isEqualTo("Asha R");
    }

    @Test
    void p7_deleteRedirectsAndRemovesUser() throws Exception {
        User user = anyUser();
        mvc.perform(post("/users/{id}/delete", user.getId()))
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attribute("message", "User deleted"));
        assertThat(repository.count()).isZero();
    }

    @Test
    void p8_htmlInNamesIsEscaped() throws Exception {
        aUser("<script>alert(1)</script>", 30, "x", "1.00");
        mvc.perform(get("/users"))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)"))));
    }

    @Test
    void rootRedirectsToUsers() throws Exception {
        mvc.perform(get("/")).andExpect(redirectedUrl("/users"));
    }

    @Test
    void externalPageRenders() throws Exception {
        mvc.perform(get("/external"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("REST call")))
                .andExpect(content().string(containsString("SOAP call")));
    }
}
