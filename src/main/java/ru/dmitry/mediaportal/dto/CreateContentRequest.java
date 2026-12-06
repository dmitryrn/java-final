package ru.dmitry.mediaportal.dto;

import ru.dmitry.mediaportal.entity.ContentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record CreateContentRequest(
        @NotNull ContentType type,
        @NotBlank @Size(max = 255) String title,
        String text,
        @Size(max = 255) String author,
        LocalDate publicationDate,
        @Size(max = 255) String url,
        @Size(max = 255) String audioUrl,
        Integer durationSeconds,
        List<@Valid EpisodeRequest> episodes
) {
}
