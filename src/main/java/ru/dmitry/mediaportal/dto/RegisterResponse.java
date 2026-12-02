package ru.dmitry.mediaportal.dto;

import java.util.UUID;

public record RegisterResponse(UUID id, String username) {
}
