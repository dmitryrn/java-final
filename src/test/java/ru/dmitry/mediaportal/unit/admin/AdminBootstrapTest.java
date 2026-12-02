package ru.dmitry.adminbootstrap;

import ru.dmitry.mediaportal.entity.Role;
import ru.dmitry.mediaportal.config.AppProperties;
import ru.dmitry.mediaportal.entity.UserEntity;
import ru.dmitry.mediaportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminBootstrapTest {
    private final UserRepository users = mock(UserRepository.class);
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final AdminBootstrap bootstrap = new AdminBootstrap();

    @Test
    void createsAdministratorWithEncodedPassword() throws Exception {
        bootstrap.createAdministrator(users, passwords, properties(" admin ", "admin-password")).run(null);

        var captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(users).save(captor.capture());
        assertThat(captor.getValue().getUsername()).isEqualTo("admin");
        assertThat(captor.getValue().getRole()).isEqualTo(Role.ADMIN);
        assertThat(passwords.matches("admin-password", captor.getValue().getPassword())).isTrue();
    }

    @Test
    void leavesExistingAdminUnchanged() throws Exception {
        when(users.findByUsername("admin"))
                .thenReturn(Optional.of(new UserEntity("admin", "original-hash", Role.ADMIN)));

        bootstrap.createAdministrator(users, passwords, properties("admin", "different-password")).run(null);

        verify(users, never()).save(any());
    }

    @Test
    void rejectsExistingRegularUser() {
        when(users.findByUsername("admin"))
                .thenReturn(Optional.of(new UserEntity("admin", "original-hash", Role.USER)));

        assertThatThrownBy(() -> bootstrap.createAdministrator(users, passwords, properties("admin", "admin-password")).run(null))
                .isInstanceOf(IllegalStateException.class);
        verify(users, never()).save(any());
    }

    @Test
    void rejectsInvalidCredentials() {
        assertThatThrownBy(() -> bootstrap.createAdministrator(users, passwords, properties("a", "short")).run(null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(users, never()).save(any());
    }

    private AppProperties properties(String username, String password) {
        return new AppProperties(new AppProperties.Jwt("", 3600), new AppProperties.Admin(username, password));
    }
}
