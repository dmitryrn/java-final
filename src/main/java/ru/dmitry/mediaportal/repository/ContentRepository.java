package ru.dmitry.mediaportal.repository;

import ru.dmitry.mediaportal.entity.Content;
import ru.dmitry.mediaportal.entity.ContentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ContentRepository extends JpaRepository<Content, UUID> {

    List<Content> findAllByOrderByCreatedAtDesc();

    List<Content> findAllByTypeOrderByCreatedAtDesc(ContentType type);
}
