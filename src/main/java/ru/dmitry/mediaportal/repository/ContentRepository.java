package ru.dmitry.mediaportal.repository;

import ru.dmitry.mediaportal.entity.Content;
import ru.dmitry.mediaportal.entity.ContentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContentRepository extends JpaRepository<Content, UUID> {

    @Override
    @EntityGraph(attributePaths = "episodes")
    Optional<Content> findById(UUID id);

    List<Content> findAllByOrderByCreatedAtDesc();

    List<Content> findAllByTypeOrderByCreatedAtDesc(ContentType type);
}
