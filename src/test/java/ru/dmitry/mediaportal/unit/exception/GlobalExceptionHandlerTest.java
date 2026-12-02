package ru.dmitry.mediaportal.exception;

import ru.dmitry.mediaportal.entity.ContentType;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final HttpServletRequest request = mock(HttpServletRequest.class);

    @Test
    void handlesNotFound() {
        when(request.getRequestURI()).thenReturn("/api/content/1");

        var result = handler.handleNotFound(new ResourceNotFoundException("missing"), request);

        assertThat(result.getStatusCode().value()).isEqualTo(404);
        assertThat(result.getBody().message()).isEqualTo("missing");
        assertThat(result.getBody().path()).isEqualTo("/api/content/1");
        assertThat(result.getBody().timestamp()).isNotNull();
    }

    @Test
    void handlesBadRequest() {
        var result = handler.handleBadRequest(new BadRequestException("invalid"), request);

        assertThat(result.getStatusCode().value()).isEqualTo(400);
        assertThat(result.getBody().message()).isEqualTo("invalid");
    }

    @Test
    void describesFirstInvalidField() {
        var exception = mock(MethodArgumentNotValidException.class);
        var bindingResult = mock(BindingResult.class);
        when(exception.getBindingResult()).thenReturn(bindingResult);
        when(bindingResult.getFieldErrors()).thenReturn(
                List.of(new FieldError("request", "username", "must not be blank")));

        var result = handler.handleBadRequest(exception, request);

        assertThat(result.getStatusCode().value()).isEqualTo(400);
        assertThat(result.getBody().message()).isEqualTo("username: must not be blank");
    }

    @Test
    void handlesValidationWithoutFieldErrors() {
        var exception = mock(MethodArgumentNotValidException.class);
        var bindingResult = mock(BindingResult.class);
        when(exception.getBindingResult()).thenReturn(bindingResult);
        when(bindingResult.getFieldErrors()).thenReturn(List.of());

        var result = handler.handleBadRequest(exception, request);

        assertThat(result.getStatusCode().value()).isEqualTo(400);
        assertThat(result.getBody().message()).isEqualTo("Validation failed");
    }

    @Test
    void handlesConflict() {
        var result = handler.handleConflict(new ConflictException("duplicate"), request);

        assertThat(result.getStatusCode().value()).isEqualTo(409);
        assertThat(result.getBody().message()).isEqualTo("duplicate");
    }

    @Test
    void handlesUnreadableJson() {
        var result = handler.handleUnreadableRequest(request);

        assertThat(result.getStatusCode().value()).isEqualTo(400);
        assertThat(result.getBody().message()).isEqualTo("Malformed JSON request");
    }

    @Test
    void handlesInvalidContentType() {
        var exception = mock(MethodArgumentTypeMismatchException.class);
        doReturn(ContentType.class).when(exception).getRequiredType();

        var result = handler.handleArgumentTypeMismatch(exception, request);

        assertThat(result.getBody().message()).isEqualTo("Invalid content type");
        assertThat(result.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void handlesInvalidId() {
        var exception = mock(MethodArgumentTypeMismatchException.class);
        when(exception.getName()).thenReturn("id");

        var result = handler.handleArgumentTypeMismatch(exception, request);

        assertThat(result.getBody().message()).isEqualTo("Invalid value for parameter: id");
        assertThat(result.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void handlesDatabaseConstraintViolation() {
        var result = handler.handleDataIntegrity(new DataIntegrityViolationException("detail"), request);

        assertThat(result.getStatusCode().value()).isEqualTo(409);
        assertThat(result.getBody().message()).isEqualTo("Data violates a database constraint");
    }
}
