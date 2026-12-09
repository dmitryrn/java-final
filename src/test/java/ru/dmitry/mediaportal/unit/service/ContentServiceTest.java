package ru.dmitry.mediaportal.unit.service;

import ru.dmitry.mediaportal.service.AnalyticsService;
import ru.dmitry.mediaportal.service.ContentService;
import ru.dmitry.mediaportal.dto.ContentResponse;
import ru.dmitry.mediaportal.dto.ContentSummary;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import ru.dmitry.mediaportal.dto.CreateContentRequest;
import ru.dmitry.mediaportal.dto.EpisodeRequest;
import ru.dmitry.mediaportal.entity.Content;
import ru.dmitry.mediaportal.entity.ContentType;
import ru.dmitry.mediaportal.exception.BadRequestException;
import ru.dmitry.mediaportal.exception.ResourceNotFoundException;
import ru.dmitry.mediaportal.repository.ContentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class ContentServiceTest {

    @Mock
    private ContentRepository contentRepository;

    @Mock
    private AnalyticsService analyticsService;

    @Test
    void createsArticleWithArticleFields() {
        ContentService service = new ContentService(contentRepository, analyticsService);
        when(contentRepository.save(any(Content.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ContentResponse response = service.create(new CreateContentRequest(
                ContentType.ARTICLE,
                "Spring Boot",
                "Article text",
                "Author",
                LocalDate.of(2026, 10, 20),
                null,
                null,
                null,
                null));

        assertThat(response.type()).isEqualTo(ContentType.ARTICLE);
        assertThat(response.title()).isEqualTo("Spring Boot");
        assertThat(response.text()).isEqualTo("Article text");
        assertThat(response.author()).isEqualTo("Author");
    }

    @Test
    void rejectsVideoWithoutDuration() {
        ContentService service = new ContentService(contentRepository, analyticsService);

        assertThatThrownBy(() -> service.create(new CreateContentRequest(
                ContentType.VIDEO,
                "Video",
                null,
                null,
                null,
                "https://example.com/video",
                null,
                null,
                null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("durationSeconds");
    }

    @Test
    void rejectsUnknownContent() {
        ContentService service = new ContentService(contentRepository, analyticsService);
        UUID id = UUID.randomUUID();
        when(contentRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(id))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createsVideo() {
        var service = new ContentService(contentRepository, analyticsService);
        when(contentRepository.save(any(Content.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(new CreateContentRequest(ContentType.VIDEO, " Video ",
                null, null, null, "https://example.com/video", null, 120, null));

        assertThat(response.type()).isEqualTo(ContentType.VIDEO);
        assertThat(response.title()).isEqualTo("Video");
        assertThat(response.url()).isEqualTo("https://example.com/video");
        assertThat(response.durationSeconds()).isEqualTo(120);
        assertThat(response.episodes()).isEmpty();
    }

    @Test
    void createsPodcastWithEpisodes() {
        var service = new ContentService(contentRepository, analyticsService);
        when(contentRepository.save(any(Content.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(new CreateContentRequest(ContentType.PODCAST, "Podcast",
                null, null, null, null, "https://example.com/audio", null,
                List.of(new EpisodeRequest(1, "Episode", 60))));

        assertThat(response.audioUrl()).isEqualTo("https://example.com/audio");
        assertThat(response.episodes()).singleElement().satisfies(episode -> {
            assertThat(episode.number()).isEqualTo(1);
            assertThat(episode.title()).isEqualTo("Episode");
            assertThat(episode.durationSeconds()).isEqualTo(60);
        });
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void rejectsInvalidContent(CreateContentRequest request, String message) {
        var service = new ContentService(contentRepository, analyticsService);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage(message);
        verify(contentRepository, never()).save(any());
    }

    private static Stream<Arguments> invalidRequests() {
        return Stream.of(
                Arguments.of(new CreateContentRequest(ContentType.ARTICLE, "Title", null, "Author",
                        LocalDate.of(2026, 1, 1), null, null, null, null), "Article text is required"),
                Arguments.of(new CreateContentRequest(ContentType.ARTICLE, "Title", "Text", " ",
                        LocalDate.of(2026, 1, 1), null, null, null, null), "Article author is required"),
                Arguments.of(new CreateContentRequest(ContentType.ARTICLE, "Title", "Text", "Author",
                        null, null, null, null, null), "Article publicationDate is required"),
                Arguments.of(new CreateContentRequest(ContentType.VIDEO, "Title", null, null,
                        null, " ", null, 10, null), "Video url is required"),
                Arguments.of(new CreateContentRequest(ContentType.VIDEO, "Title", null, null,
                        null, "https://example.com", null, 0, null), "Video durationSeconds must be positive"),
                Arguments.of(new CreateContentRequest(ContentType.PODCAST, "Title", null, null,
                        null, null, " ", null, List.of()), "Podcast audioUrl is required"),
                Arguments.of(new CreateContentRequest(ContentType.PODCAST, "Title", null, null,
                        null, null, "https://example.com", null, List.of()), "Podcast episodes are required"));
    }

    @Test
    void listsAllAndFiltersByType() {
        var service = new ContentService(contentRepository, analyticsService);
        var summary = new ContentSummary(UUID.randomUUID(), ContentType.ARTICLE, "Article", null, null);
        var pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        var page = new PageImpl<>(List.of(summary), pageable, 1);
        when(contentRepository.findSummaries(pageable)).thenReturn(page);
        when(contentRepository.findSummariesByType(ContentType.ARTICLE, pageable)).thenReturn(page);

        assertThat(service.findAll(null, 0, 20).content()).singleElement().satisfies(item -> assertThat(item.title()).isEqualTo("Article"));
        assertThat(service.findAll(ContentType.ARTICLE, 0, 20).content()).singleElement()
                .satisfies(item -> assertThat(item.type()).isEqualTo(ContentType.ARTICLE));
    }

    @Test
    void updatesExistingContent() {
        var service = new ContentService(contentRepository, analyticsService);
        var id = UUID.randomUUID();
        var existing = new Content();
        existing.setType(ContentType.ARTICLE);
        existing.setText("Old");
        existing.setAuthor("Old author");
        when(contentRepository.findById(id)).thenReturn(Optional.of(existing));
        when(contentRepository.saveAndFlush(existing)).thenReturn(existing);

        var response = service.update(id, new CreateContentRequest(ContentType.VIDEO, "New",
                null, null, null, "https://example.com/video", null, 30, null));

        assertThat(response.type()).isEqualTo(ContentType.VIDEO);
        assertThat(response.text()).isNull();
        assertThat(response.author()).isNull();
        assertThat(response.url()).isEqualTo("https://example.com/video");
        verify(contentRepository).saveAndFlush(existing);
    }

    @Test
    void rejectsUpdateForUnknownContent() {
        var service = new ContentService(contentRepository, analyticsService);
        var id = UUID.randomUUID();
        when(contentRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(id, new CreateContentRequest(ContentType.VIDEO, "Video",
                null, null, null, "https://example.com", null, 10, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deletesExistingContent() {
        var service = new ContentService(contentRepository, analyticsService);
        var id = UUID.randomUUID();
        when(contentRepository.existsById(id)).thenReturn(true);

        service.delete(id);

        verify(contentRepository).deleteById(id);
    }

    @Test
    void rejectsDeletingUnknownContent() {
        var service = new ContentService(contentRepository, analyticsService);
        var id = UUID.randomUUID();

        assertThatThrownBy(() -> service.delete(id)).isInstanceOf(ResourceNotFoundException.class);
        verify(contentRepository, never()).deleteById(id);
    }

    @Test
    void registersViewForExistingContent() {
        var service = new ContentService(contentRepository, analyticsService);
        var id = UUID.randomUUID();
        when(contentRepository.existsById(id)).thenReturn(true);
        when(analyticsService.registerView(id)).thenReturn(3L);

        var response = service.registerView(id);

        assertThat(response.contentId()).isEqualTo(id);
        assertThat(response.totalViews()).isEqualTo(3);
    }

    @Test
    void rejectsViewForUnknownContent() {
        var service = new ContentService(contentRepository, analyticsService);
        var id = UUID.randomUUID();

        assertThatThrownBy(() -> service.registerView(id)).isInstanceOf(ResourceNotFoundException.class);
        verify(analyticsService, never()).registerView(id);
    }

    @Test
    void popularWithEmptyRankingDoesNotQueryDatabase() {
        var service = new ContentService(contentRepository, analyticsService);
        when(analyticsService.topContent(10)).thenReturn(new LinkedHashMap<>());

        assertThat(service.popular(10)).isEmpty();
        verifyNoInteractions(contentRepository);
    }

    @Test
    void popularSkipsDeletedContent() {
        var service = new ContentService(contentRepository, analyticsService);
        var existingId = UUID.randomUUID();
        var missingId = UUID.randomUUID();
        var ranking = new LinkedHashMap<UUID, Long>();
        ranking.put(existingId, 5L);
        ranking.put(missingId, 2L);
        var existing = new Content();
        ReflectionTestUtils.setField(existing, "id", existingId);
        existing.setType(ContentType.ARTICLE);
        existing.setTitle("Article");
        when(analyticsService.topContent(10)).thenReturn(ranking);
        when(contentRepository.findAllWithEpisodesByIdIn(ranking.keySet())).thenReturn(List.of(existing));

        assertThat(service.popular(10)).singleElement().satisfies(item -> {
            assertThat(item.content().title()).isEqualTo("Article");
            assertThat(item.views()).isEqualTo(5);
        });
        verify(contentRepository).findAllWithEpisodesByIdIn(ranking.keySet());
        verify(contentRepository, never()).findById(any());
    }
}
