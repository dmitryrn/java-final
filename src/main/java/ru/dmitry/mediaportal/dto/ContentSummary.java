package ru.dmitry.mediaportal.dto;

import ru.dmitry.mediaportal.entity.ContentType;

import java.time.Instant;
import java.util.UUID;

public record ContentSummary(UUID id, ContentType type, String title, Instant createdAt, Instant updatedAt) {
}
