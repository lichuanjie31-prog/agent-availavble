package com.youkeda.assistant.infrastructure.persistence.note.oauth;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NotionOAuthStateRepository extends JpaRepository<NotionOAuthStateEntity, String> {
}
