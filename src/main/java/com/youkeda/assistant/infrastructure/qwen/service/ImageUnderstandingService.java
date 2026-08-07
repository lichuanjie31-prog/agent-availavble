package com.youkeda.assistant.infrastructure.qwen.service;

/** 识别图片中的文字、对象、场景与结构化信息。 */
public interface ImageUnderstandingService {
    String understand(String imageDataUri);
}
