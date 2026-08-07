package com.youkeda.assistant.platform.agent.workflow.contract;

/**
 * 多模态内容片段
 *
 * @param type 内容类型，如 "image_url"、"input_audio"
 * @param data data URI 或 base64 编码数据
 */
public record MultimodalPart(
        String type,
        String data
) {}
