package com.sk.usermanager.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private Integer age;

    @Column(nullable = false, length = 255)
    private String address;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal salary;

    protected User() {
        // for JPA
    }

    public User(String name, Integer age, String address, BigDecimal salary) {
        this.name = name;
        this.age = age;
        this.address = address;
        this.salary = salary;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public Integer getAge() { return age; }
    public String getAddress() { return address; }
    public BigDecimal getSalary() { return salary; }

    public void setName(String name) { this.name = name; }
    public void setAge(Integer age) { this.age = age; }
    public void setAddress(String address) { this.address = address; }
    public void setSalary(BigDecimal salary) { this.salary = salary; }
}
