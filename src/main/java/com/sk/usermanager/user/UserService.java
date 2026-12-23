package com.sk.usermanager.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class UserService {

    private final UserRepository repository;

    public UserService(UserRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Page<UserDto> list(String search, Pageable pageable) {
        Page<User> page = (search == null || search.isBlank())
                ? repository.findAll(pageable)
                : repository.findByNameContainingIgnoreCase(search.trim(), pageable);
        return page.map(UserDto::from);
    }

    @Transactional(readOnly = true)
    public UserDto get(Long id) {
        return UserDto.from(find(id));
    }

    @Transactional
    public UserDto create(UserDto dto) {
        User user = new User(dto.name().trim(), dto.age(), dto.address().trim(), money(dto));
        return UserDto.from(repository.save(user));
    }

    @Transactional
    public UserDto update(Long id, UserDto dto) {
        User user = find(id);
        user.setName(dto.name().trim());
        user.setAge(dto.age());
        user.setAddress(dto.address().trim());
        user.setSalary(money(dto));
        return UserDto.from(repository.save(user));
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(find(id));
    }

    private static BigDecimal money(UserDto dto) {
        return dto.salary().setScale(2, RoundingMode.UNNECESSARY);
    }

    private User find(Long id) {
        return repository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
