package com.sk.usermanager.user;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UserDto(
        Long id,

        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "Name must be at most 100 characters")
        String name,

        @NotNull(message = "Age is required")
        @Min(value = 0, message = "Age must be between 0 and 150")
        @Max(value = 150, message = "Age must be between 0 and 150")
        Integer age,

        @NotBlank(message = "Address is required")
        @Size(max = 255, message = "Address must be at most 255 characters")
        String address,

        @NotNull(message = "Salary is required")
        @DecimalMin(value = "0.00", message = "Salary must not be negative")
        @Digits(integer = 10, fraction = 2, message = "Salary must have at most 10 digits and 2 decimals")
        BigDecimal salary
) {

    public static UserDto from(User user) {
        return new UserDto(user.getId(), user.getName(), user.getAge(), user.getAddress(), user.getSalary());
    }
}
