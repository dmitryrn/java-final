package ru.dmitry.mediaportal.service;

import ru.dmitry.mediaportal.dto.ContentResponse;
import ru.dmitry.mediaportal.dto.ContentPage;
import ru.dmitry.mediaportal.dto.CreateContentRequest;
import ru.dmitry.mediaportal.dto.EpisodeRequest;
import ru.dmitry.mediaportal.dto.PopularContentResponse;
import ru.dmitry.mediaportal.dto.ViewResponse;
import ru.dmitry.mediaportal.entity.Content;
import ru.dmitry.mediaportal.entity.ContentType;
import ru.dmitry.mediaportal.entity.Episode;
import ru.dmitry.mediaportal.exception.BadRequestException;
import ru.dmitry.mediaportal.exception.ResourceNotFoundException;
import ru.dmitry.mediaportal.repository.ContentRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ContentService {

    private final ContentRepository contentRepository;
    private final AnalyticsService analyticsService;

    public ContentService(ContentRepository contentRepository, AnalyticsService analyticsService) {
        this.contentRepository = contentRepository;
        this.analyticsService = analyticsService;
    }

    @Transactional
    public ContentResponse create(CreateContentRequest request) {
        validate(request);

        Content content = new Content();
        applyRequest(content, request);
        return ContentResponse.from(contentRepository.save(content));
    }

    @Transactional(readOnly = true)
    public ContentPage findAll(ContentType type, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        var result = type == null
                ? contentRepository.findSummaries(pageable)
                : contentRepository.findSummariesByType(type, pageable);
        return new ContentPage(result.getContent(), page, size, result.getTotalElements(), result.getTotalPages());
    }

    @Cacheable(cacheNames = "content", key = "#id")
    @Transactional(readOnly = true)
    public ContentResponse findById(UUID id) {
        return contentRepository.findById(id)
                .map(ContentResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Content not found: " + id));
    }

    @CacheEvict(cacheNames = "content", key = "#id")
    @Transactional
    public ContentResponse update(UUID id, CreateContentRequest request) {
        validate(request);

        Content content = contentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Content not found: " + id));
        applyRequest(content, request);
        return ContentResponse.from(contentRepository.saveAndFlush(content));
    }

    @CacheEvict(cacheNames = "content", key = "#id")
    @Transactional
    public void delete(UUID id) {
        if (!contentRepository.existsById(id)) {
            throw new ResourceNotFoundException("Content not found: " + id);
        }
        contentRepository.deleteById(id);
    }

    public ViewResponse registerView(UUID id) {
        if (!contentRepository.existsById(id)) {
            throw new ResourceNotFoundException("Content not found: " + id);
        }
        return new ViewResponse(id, analyticsService.registerView(id));
    }

    public List<PopularContentResponse> popular(int limit) {
        var ranking = analyticsService.topContent(limit);
        if (ranking.isEmpty()) {
            return List.of();
        }

        var content = contentRepository.findAllWithEpisodesByIdIn(ranking.keySet()).stream()
                .collect(Collectors.toMap(Content::getId, Function.identity()));

        return ranking.entrySet().stream()
                .filter(entry -> content.containsKey(entry.getKey()))
                .map(entry -> new PopularContentResponse(ContentResponse.from(content.get(entry.getKey())), entry.getValue()))
                .toList();
    }

    private void validate(CreateContentRequest request) {
        if (request.type() == ContentType.ARTICLE) {
            requireText(request.text(), "Article text is required");
            requireText(request.author(), "Article author is required");
            if (request.publicationDate() == null) {
                throw new BadRequestException("Article publicationDate is required");
            }
            return;
        }

        if (request.type() == ContentType.VIDEO) {
            requireText(request.url(), "Video url is required");
            requirePositive(request.durationSeconds(), "Video durationSeconds must be positive");
            return;
        }

        if (request.type() == ContentType.PODCAST) {
            requireText(request.audioUrl(), "Podcast audioUrl is required");
            if (request.episodes() == null || request.episodes().isEmpty()) {
                throw new BadRequestException("Podcast episodes are required");
            }
        }
    }

    private void applyRequest(Content content, CreateContentRequest request) {
        content.setType(request.type());
        content.setTitle(request.title().trim());
        content.setText(null);
        content.setAuthor(null);
        content.setPublicationDate(null);
        content.setUrl(null);
        content.setAudioUrl(null);
        content.setDurationSeconds(null);
        content.setEpisodes(new ArrayList<>());

        switch (request.type()) {
            case ARTICLE -> {
                content.setText(request.text());
                content.setAuthor(request.author());
                content.setPublicationDate(request.publicationDate());
            }
            case VIDEO -> {
                content.setUrl(request.url());
                content.setDurationSeconds(request.durationSeconds());
            }
            case PODCAST -> {
                content.setAudioUrl(request.audioUrl());
                content.setEpisodes(toEpisodes(request.episodes()));
            }
        }
    }

    private List<Episode> toEpisodes(List<EpisodeRequest> episodes) {
        return episodes.stream()
                .map(episode -> new Episode(
                        episode.number(),
                        episode.title(),
                        episode.durationSeconds()))
                .toList();
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(message);
        }
    }

    private void requirePositive(Integer value, String message) {
        if (value == null || value <= 0) {
            throw new BadRequestException(message);
        }
    }
}
