package ru.dmitry.mediaportal.repository;

import ru.dmitry.mediaportal.entity.Content;
import ru.dmitry.mediaportal.entity.ContentType;
import ru.dmitry.mediaportal.dto.ContentSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContentRepository extends JpaRepository<Content, UUID> {

    @Override
    @EntityGraph(attributePaths = "episodes")
    Optional<Content> findById(UUID id);

    @EntityGraph(attributePaths = "episodes")
    @Query("select distinct c from Content c where c.id in :ids")
    @Transactional(readOnly = true)
    List<Content> findAllWithEpisodesByIdIn(@Param("ids") Collection<UUID> ids);

    @Query("select new ru.dmitry.mediaportal.dto.ContentSummary(c.id, c.type, c.title, c.createdAt, c.updatedAt) from Content c")
    Page<ContentSummary> findSummaries(Pageable pageable);

    @Query("select new ru.dmitry.mediaportal.dto.ContentSummary(c.id, c.type, c.title, c.createdAt, c.updatedAt) from Content c where c.type = :type")
    Page<ContentSummary> findSummariesByType(@Param("type") ContentType type, Pageable pageable);
}
