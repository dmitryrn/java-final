package ru.dmitry.mediaportal.dto;

import ru.dmitry.mediaportal.entity.Episode;

public record EpisodeResponse(
        Integer number,
        String title,
        Integer durationSeconds
) {
    public static EpisodeResponse from(Episode episode) {
        return new EpisodeResponse(
                episode.getNumber(),
                episode.getTitle(),
                episode.getDurationSeconds()
        );
    }
}
