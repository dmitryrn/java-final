package ru.dmitry.mediaportal.dto;

public record AuthResponse(
        String token,
        String tokenType
) {
}
