package com.sk.usermanager.user;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Form-backing object for the HTML pages. Unlike the {@link UserDto} record it is a plain mutable bean, so
 * Spring can still build it (and keep the typed text for redisplay) when a field holds something like "abc"
 * in a number box. The validation rules and messages are the same as in {@link UserDto}.
 */
public class UserForm {

    private Long id;

    @NotBlank(message = "Name is required")
    @Size(max = 100, message = "Name must be at most 100 characters")
    private String name;

    @NotNull(message = "Age is required")
    @Min(value = 0, message = "Age must be between 0 and 150")
    @Max(value = 150, message = "Age must be between 0 and 150")
    private Integer age;

    @NotBlank(message = "Address is required")
    @Size(max = 255, message = "Address must be at most 255 characters")
    private String address;

    @NotNull(message = "Salary is required")
    @DecimalMin(value = "0.00", message = "Salary must not be negative")
    @Digits(integer = 10, fraction = 2, message = "Salary must have at most 10 digits and 2 decimals")
    private BigDecimal salary;

    public static UserForm from(UserDto dto) {
        UserForm form = new UserForm();
        form.id = dto.id();
        form.name = dto.name();
        form.age = dto.age();
        form.address = dto.address();
        form.salary = dto.salary();
        return form;
    }

    public UserDto toDto() {
        return new UserDto(id, name, age, address, salary);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public BigDecimal getSalary() { return salary; }
    public void setSalary(BigDecimal salary) { this.salary = salary; }
}
