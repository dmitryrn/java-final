package ru.dmitry.mediaportal.unit.controller;

import ru.dmitry.mediaportal.controller.AuthController;
import ru.dmitry.mediaportal.dto.AuthResponse;
import ru.dmitry.mediaportal.dto.LoginRequest;
import ru.dmitry.mediaportal.dto.RegisterRequest;
import ru.dmitry.mediaportal.dto.RegisterResponse;
import ru.dmitry.mediaportal.service.AuthService;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthControllerTest {
    @Test
    void registerReturnsCreatedUser() {
        var service = mock(AuthService.class);
        var request = new RegisterRequest("editor", "password123");
        var expected = new RegisterResponse(UUID.randomUUID(), "editor");
        when(service.register(request)).thenReturn(expected);

        var response = new AuthController(service).register(request);

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getBody()).isEqualTo(expected);
    }

    @Test
    void loginReturnsToken() {
        var service = mock(AuthService.class);
        var request = new LoginRequest("editor", "password123");
        var expected = new AuthResponse("token", "Bearer");
        when(service.login(request)).thenReturn(expected);

        assertThat(new AuthController(service).login(request)).isEqualTo(expected);
    }
}
