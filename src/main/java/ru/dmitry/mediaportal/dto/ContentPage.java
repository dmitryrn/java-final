package ru.dmitry.mediaportal.dto;

import java.util.List;

public record ContentPage(List<ContentSummary> content, int page, int size, long totalElements, int totalPages) {
}
