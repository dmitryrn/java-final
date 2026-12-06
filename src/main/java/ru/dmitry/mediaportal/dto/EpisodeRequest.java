package ru.dmitry.mediaportal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record EpisodeRequest(
        @NotNull @Positive Integer number,
        @NotBlank @Size(max = 255) String title,
        @NotNull @Positive Integer durationSeconds
) {
}
