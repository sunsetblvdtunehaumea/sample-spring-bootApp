package com.sk.usermanager.user;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class UserDtoValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<String> invalidFields(UserDto dto) {
        return validator.validate(dto).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString)
                .collect(Collectors.toSet());
    }

    private static UserDto valid() {
        return new UserDto(null, "Asha", 34, "12 MG Road", new BigDecimal("100.00"));
    }

    private static UserDto with(String name, Integer age, String address, BigDecimal salary) {
        return new UserDto(null, name, age, address, salary);
    }

    @Test
    void validDtoHasNoViolations() {
        assertThat(invalidFields(valid())).isEmpty();
    }

    @Test
    void v1_blankNameIsRejected() {
        assertThat(invalidFields(with("  ", 34, "x", BigDecimal.ONE))).containsExactly("name");
    }

    @Test
    void v2_nameOver100CharsIsRejected() {
        assertThat(invalidFields(with("a".repeat(101), 34, "x", BigDecimal.ONE))).containsExactly("name");
        assertThat(invalidFields(with("a".repeat(100), 34, "x", BigDecimal.ONE))).isEmpty();
    }

    @Test
    void v3_ageOutsideRangeIsRejected() {
        assertThat(invalidFields(with("a", -1, "x", BigDecimal.ONE))).containsExactly("age");
        assertThat(invalidFields(with("a", 151, "x", BigDecimal.ONE))).containsExactly("age");
    }

    @Test
    void v4_ageBoundariesAreValid() {
        assertThat(invalidFields(with("a", 0, "x", BigDecimal.ONE))).isEmpty();
        assertThat(invalidFields(with("a", 150, "x", BigDecimal.ONE))).isEmpty();
    }

    @Test
    void v5_blankOrTooLongAddressIsRejected() {
        assertThat(invalidFields(with("a", 1, " ", BigDecimal.ONE))).containsExactly("address");
        assertThat(invalidFields(with("a", 1, "x".repeat(256), BigDecimal.ONE))).containsExactly("address");
    }

    @Test
    void v6_negativeSalaryIsRejected() {
        assertThat(invalidFields(with("a", 1, "x", new BigDecimal("-0.01")))).containsExactly("salary");
    }

    @Test
    void v7_zeroSalaryIsValid() {
        assertThat(invalidFields(with("a", 1, "x", new BigDecimal("0.00")))).isEmpty();
    }

    @Test
    void v8_salaryWithThreeDecimalsIsRejected() {
        assertThat(invalidFields(with("a", 1, "x", new BigDecimal("10.001")))).containsExactly("salary");
    }

    @Test
    void v9_nullFieldsAreRejected() {
        assertThat(invalidFields(with(null, null, null, null)))
                .containsExactlyInAnyOrder("name", "age", "address", "salary");
    }
}
