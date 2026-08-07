package com.youkeda.assistant.channel.web.conversation;

import com.youkeda.assistant.channel.web.WebResourceOwner;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.Instant;

/**
 * Web 工作台会话。
 *
 * <p>每个会话归一个 owner 所有（匿名用户或已登录用户），状态为 {@code ACTIVE} 或 {@code DELETED}（软删除）。
 */
@Entity
@Table(name = "web_conversation", indexes = {
        @Index(name = "idx_wc_owner_updated", columnList = "ownerType,ownerId,updatedAt"),
        @Index(name = "idx_wc_owner_status", columnList = "ownerType,ownerId,status")
})
@Data
public class WebConversation implements WebResourceOwner {

    public enum Status { ACTIVE, DELETED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String ownerType;

    @Column(nullable = false, length = 128)
    private String ownerId;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Status status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Override
    public String ownerId() {
        return getOwnerId();
    }
}
