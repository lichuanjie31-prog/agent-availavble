package com.youkeda.assistant.infrastructure.persistence.note.oauth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "notion_oauth_state")
public class NotionOAuthStateEntity {
    @Id
    @Column(length = 100)
    private String state;
    @Column(nullable = false, length = 160)
    private String userId;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String codeVerifier;
    @Column(nullable = false)
    private String clientId;
    @Column(columnDefinition = "TEXT")
    private String clientSecret;
    @Column(nullable = false, length = 1000)
    private String redirectUri;
    @Column(nullable = false)
    private LocalDateTime expiresAt;
}
