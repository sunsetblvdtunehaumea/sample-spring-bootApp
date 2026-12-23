package com.sk.usermanager;

import com.sk.usermanager.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Whole-application flows: real database, stubbed external services. */
class UsermanagerApplicationTests extends IntegrationTestBase {

    @Test
    void i5_contextLoadsOnCleanDatabaseAndMigrationRan() {
        assertThat(repository.count()).isZero();
    }

    @Test
    void i1_userCreatedThroughApiShowsOnUsersPage() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Maria Garcia","age":52,"address":"Calle Mayor 5, Madrid","salary":88000}"""))
                .andExpect(status().isCreated());

        mvc.perform(get("/users"))
                .andExpect(content().string(containsString("Maria Garcia")))
                .andExpect(content().string(containsString("Calle Mayor 5, Madrid")))
                .andExpect(content().string(containsString("88,000.00")));
    }

    @Test
    void i2_createUpdateDeleteThroughApiLeavesNoRows() throws Exception {
        String location = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"A","age":20,"address":"x","salary":1}"""))
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(put(location).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"B","age":21,"address":"y","salary":2}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("B"));
        assertThat(repository.findAll()).extracting(User::getName).containsExactly("B");

        mvc.perform(delete(location)).andExpect(status().isNoContent());
        assertThat(repository.count()).isZero();
    }
}
