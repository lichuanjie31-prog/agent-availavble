package com.youkeda.assistant.infrastructure.persistence.note.connection;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NotionConnectionRepository extends JpaRepository<NotionConnectionEntity, String> {
}
