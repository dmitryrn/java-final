package ru.dmitry.mediaportal.dto;

public record PopularContentResponse(
        ContentResponse content,
        long views
) {
}
