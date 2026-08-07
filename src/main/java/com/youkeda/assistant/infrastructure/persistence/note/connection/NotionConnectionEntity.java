package com.youkeda.assistant.infrastructure.persistence.note.connection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "notion_connection")
public class NotionConnectionEntity {
    @Id
    @Column(length = 160)
    private String userId;
    @Column(columnDefinition = "TEXT")
    private String accessToken;
    @Column(columnDefinition = "TEXT")
    private String refreshToken;
    @Column(columnDefinition = "TEXT")
    private String clientSecret;
    private String clientId;
    private LocalDateTime tokenExpiresAt;
    private String workspaceName;
    private String dataSourceId;
    @Column(length = 1000)
    private String databaseUrl;
    private Long lastExportedMessageId;
    private boolean connected;
    private LocalDateTime updatedAt;
}
