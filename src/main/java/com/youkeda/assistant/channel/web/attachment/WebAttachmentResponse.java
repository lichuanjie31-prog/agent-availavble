package com.youkeda.assistant.channel.web.attachment;

import java.time.Instant;

public record WebAttachmentResponse(
        Long id,
        String fileName,
        String contentType,
        long size,
        String status,
        String errorMessage,
        Instant createdAt) {

    static WebAttachmentResponse from(WebAttachment value) {
        return new WebAttachmentResponse(value.getId(), value.getFileName(),
                value.getContentType(), value.getSize(), value.getStatus().name(),
                value.getErrorMessage(), value.getCreatedAt());
    }
}
