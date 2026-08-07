package com.youkeda.assistant.platform.memory.conversation.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Table(name = "chat_message", indexes = {
        @Index(name = "idx_chat_user_turn", columnList = "userId,turnSequence,messageSequence"),
        @Index(name = "idx_chat_user_created", columnList = "userId,id")
}, uniqueConstraints = {
        @UniqueConstraint(name = "uk_chat_user_external", columnNames = {"userId", "externalMessageId"}),
        @UniqueConstraint(name = "uk_chat_turn_message_seq", columnNames = {"turnId", "messageSequence"})
})
@Data
public class ChatMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id; // 主键，自动生成

    @Column(nullable = false)
    private String userId; // 新增，记录是谁的消息

    @Column(nullable = false)
    private String role; // "system", "user", "assistant"

    private String turnId;

    private Long turnSequence;

    private Integer messageSequence;

    /** 仅用户入站消息设置，用于防止微信重复投递。 */
    private String externalMessageId;

    private String messageType;

    @Column(columnDefinition = "TEXT")
    private String metadataJson;

    @Column(columnDefinition = "TEXT")
    private String content;// 消息内容

    private LocalDateTime timestamp;// 消息时间
}



