package ru.dmitry.mediaportal.controller;

import ru.dmitry.mediaportal.dto.ContentResponse;
import ru.dmitry.mediaportal.dto.ContentPage;
import ru.dmitry.mediaportal.dto.CreateContentRequest;
import ru.dmitry.mediaportal.dto.ErrorResponse;
import ru.dmitry.mediaportal.dto.PopularContentResponse;
import ru.dmitry.mediaportal.dto.ViewResponse;
import ru.dmitry.mediaportal.entity.ContentType;
import ru.dmitry.mediaportal.service.ContentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/content")
@Validated
@Tag(name = "Content", description = "Content management and popularity API")
public class ContentController {

    private final ContentService contentService;

    public ContentController(ContentService contentService) {
        this.contentService = contentService;
    }

    @PostMapping
    @Operation(summary = "Create content")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Content created"),
            @ApiResponse(responseCode = "400", description = "Invalid request",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
            @ApiResponse(responseCode = "403", description = "Administrator role required", content = @Content)
    })
    public ResponseEntity<ContentResponse> create(
            @Valid @RequestBody CreateContentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(contentService.create(request));
    }

    @GetMapping
    @Operation(summary = "List content")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Content list"),
            @ApiResponse(responseCode = "400", description = "Invalid content type or pagination",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ContentPage findAll(
            @RequestParam(required = false) ContentType type,
            @RequestParam(defaultValue = "0") @Min(0) @Max(21474836) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return contentService.findAll(type, page, size);
    }

    @GetMapping("/popular")
    @Operation(summary = "Get the most-viewed content for the current hour")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Popularity ranking"),
            @ApiResponse(responseCode = "400", description = "Invalid limit",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Analytics temporarily unavailable",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    public List<PopularContentResponse> popular(
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return contentService.popular(limit);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get content by ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Content found"),
            @ApiResponse(responseCode = "400", description = "Invalid ID",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Content not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ContentResponse findById(@PathVariable UUID id) {
        return contentService.findById(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace content")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Content updated"),
            @ApiResponse(responseCode = "400", description = "Invalid ID or request",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
            @ApiResponse(responseCode = "403", description = "Administrator role required", content = @Content),
            @ApiResponse(responseCode = "404", description = "Content not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ContentResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody CreateContentRequest request) {
        return contentService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete content")
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Content deleted", content = @Content),
            @ApiResponse(responseCode = "400", description = "Invalid ID",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
            @ApiResponse(responseCode = "403", description = "Administrator role required", content = @Content),
            @ApiResponse(responseCode = "404", description = "Content not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        contentService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/views")
    @Operation(summary = "Record a content view")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "View recorded"),
            @ApiResponse(responseCode = "400", description = "Invalid ID",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Content not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Analytics temporarily unavailable",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ViewResponse registerView(@PathVariable UUID id) {
        return contentService.registerView(id);
    }
}
