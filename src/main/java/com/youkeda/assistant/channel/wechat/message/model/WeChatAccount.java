package com.youkeda.assistant.channel.wechat.message.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "wechat_account", indexes = {
        @Index(name = "idx_wechat_account_status", columnList = "status,enabled"),
        @Index(name = "idx_wechat_account_bot", columnList = "botId")
}, uniqueConstraints = @UniqueConstraint(
        name = "uk_wechat_account_bot_id", columnNames = "botId"))
@Getter
@Setter
public class WeChatAccount {
    @Id
    @Column(length = 36)
    private String accountId;

    @Column(length = 128)
    private String displayName;

    @Column(length = 128)
    private String botId;

    @Column(length = 128)
    private String botUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private WeChatAccountStatus status;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String resumeContext;

    @Column(nullable = false)
    private boolean enabled;

    private Instant createdAt;
    private Instant updatedAt;
    private Instant lastActiveAt;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String lastError;
}
