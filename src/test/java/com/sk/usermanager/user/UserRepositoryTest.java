package com.sk.usermanager.user;

import com.sk.usermanager.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs against the real PostgreSQL container, with the real Flyway migration applied. */
class UserRepositoryTest extends IntegrationTestBase {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void r1_migrationCreatesUsersTableWithExpectedColumns() {
        List<String> columns = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'users' ORDER BY ordinal_position",
                String.class);
        assertThat(columns).containsExactly("id", "name", "age", "address", "salary");
    }

    @Test
    void r2_saveAndFindByIdRoundTripsAllFields() {
        User saved = aUser("Asha Raman", 34, "12 MG Road, Chennai", "72500.50");

        User found = repository.findById(saved.getId()).orElseThrow();

        assertThat(found.getName()).isEqualTo("Asha Raman");
        assertThat(found.getAge()).isEqualTo(34);
        assertThat(found.getAddress()).isEqualTo("12 MG Road, Chennai");
        assertThat(found.getSalary()).isEqualTo(new BigDecimal("72500.50"));
    }

    @Test
    void r3_searchIsCaseInsensitiveAndPartial() {
        aUser("Asha Raman", 34, "x", "1.00");
        aUser("John Smith", 45, "y", "2.00");

        Page<User> result = repository.findByNameContainingIgnoreCase("ASH", PageRequest.of(0, 10));

        assertThat(result.getContent()).extracting(User::getName).containsExactly("Asha Raman");
    }

    @Test
    void r4_searchWithNoMatchReturnsEmptyPage() {
        aUser("Asha Raman", 34, "x", "1.00");
        assertThat(repository.findByNameContainingIgnoreCase("zzz", PageRequest.of(0, 10))).isEmpty();
    }

    @Test
    void r5_databaseRejectsAgeOutsideRange() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO users (name, age, address, salary) VALUES ('A', 200, 'x', 1)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void r6_databaseRejectsNegativeSalary() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO users (name, age, address, salary) VALUES ('A', 30, 'x', -1)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void r7_pagingAndSortingAreRespected() {
        for (String name : List.of("Echo", "Alpha", "Delta", "Bravo", "Charlie")) {
            aUser(name, 30, "x", "1.00");
        }

        Page<User> second = repository.findAll(PageRequest.of(1, 2, Sort.by("name")));

        assertThat(second.getTotalElements()).isEqualTo(5);
        assertThat(second.getContent()).extracting(User::getName).containsExactly("Charlie", "Delta");
    }
}
