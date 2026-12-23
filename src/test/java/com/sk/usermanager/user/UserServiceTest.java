package com.sk.usermanager.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository repository;

    private UserService service() {
        return new UserService(repository);
    }

    private static UserDto dto(String salary) {
        return new UserDto(null, "  Asha Raman ", 34, " 12 MG Road ", new BigDecimal(salary));
    }

    @Test
    void u1_createSavesTrimmedValuesAndReturnsGeneratedId() {
        when(repository.save(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(saved, "id", 7L);
            return saved;
        });

        UserDto created = service().create(dto("72500"));

        assertThat(created.id()).isEqualTo(7L);
        assertThat(created.name()).isEqualTo("Asha Raman");
        assertThat(created.address()).isEqualTo("12 MG Road");
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getAge()).isEqualTo(34);
    }

    @Test
    void u2_getUnknownIdThrows() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().get(99L)).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void u3_updateChangesFieldsButKeepsId() {
        User existing = new User("Old", 20, "Old address", new BigDecimal("1.00"));
        org.springframework.test.util.ReflectionTestUtils.setField(existing, "id", 5L);
        when(repository.findById(5L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        UserDto updated = service().update(5L, dto("80000.50"));

        assertThat(updated.id()).isEqualTo(5L);
        assertThat(updated.name()).isEqualTo("Asha Raman");
        assertThat(updated.salary()).isEqualByComparingTo("80000.50");
    }

    @Test
    void u4_updateUnknownIdThrows() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().update(99L, dto("1"))).isInstanceOf(UserNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void u5_deleteUnknownIdThrows() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service().delete(99L)).isInstanceOf(UserNotFoundException.class);
        verify(repository, never()).delete(any());
    }

    @Test
    void u6_salaryKeepsTwoDecimals() {
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDto created = service().create(dto("72500"));

        assertThat(created.salary()).isEqualTo(new BigDecimal("72500.00"));
        assertThat(created.salary().scale()).isEqualTo(2);
    }
}
