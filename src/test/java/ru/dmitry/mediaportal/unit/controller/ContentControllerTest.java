package ru.dmitry.mediaportal.unit.controller;

import ru.dmitry.mediaportal.controller.ContentController;
import ru.dmitry.mediaportal.dto.ContentResponse;
import ru.dmitry.mediaportal.dto.ContentPage;
import ru.dmitry.mediaportal.dto.CreateContentRequest;
import ru.dmitry.mediaportal.dto.PopularContentResponse;
import ru.dmitry.mediaportal.dto.ViewResponse;
import ru.dmitry.mediaportal.entity.ContentType;
import ru.dmitry.mediaportal.service.ContentService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ContentControllerTest {
    private final ContentService service = mock(ContentService.class);
    private final ContentController controller = new ContentController(service);

    @Test
    void createsContent() {
        var request = mock(CreateContentRequest.class);
        var expected = mock(ContentResponse.class);
        when(service.create(request)).thenReturn(expected);

        var response = controller.create(request);

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getBody()).isSameAs(expected);
    }

    @Test
    void listsContentByType() {
        var expected = new ContentPage(List.of(), 0, 20, 0, 0);
        when(service.findAll(ContentType.ARTICLE, 0, 20)).thenReturn(expected);

        assertThat(controller.findAll(ContentType.ARTICLE, 0, 20)).isEqualTo(expected);
    }

    @Test
    void returnsPopularContent() {
        var expected = List.of(mock(PopularContentResponse.class));
        when(service.popular(10)).thenReturn(expected);

        assertThat(controller.popular(10)).isEqualTo(expected);
    }

    @Test
    void returnsContentById() {
        var id = UUID.randomUUID();
        var expected = mock(ContentResponse.class);
        when(service.findById(id)).thenReturn(expected);

        assertThat(controller.findById(id)).isSameAs(expected);
    }

    @Test
    void updatesContent() {
        var id = UUID.randomUUID();
        var request = mock(CreateContentRequest.class);
        var expected = mock(ContentResponse.class);
        when(service.update(id, request)).thenReturn(expected);

        assertThat(controller.update(id, request)).isSameAs(expected);
    }

    @Test
    void deletesContent() {
        var id = UUID.randomUUID();

        var response = controller.delete(id);

        assertThat(response.getStatusCode().value()).isEqualTo(204);
        assertThat(response.getBody()).isNull();
        verify(service).delete(id);
    }

    @Test
    void registersView() {
        var id = UUID.randomUUID();
        var expected = new ViewResponse(id, 2);
        when(service.registerView(id)).thenReturn(expected);

        assertThat(controller.registerView(id)).isEqualTo(expected);
    }
}
