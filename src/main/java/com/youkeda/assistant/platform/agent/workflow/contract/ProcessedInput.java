package com.youkeda.assistant.platform.agent.workflow.contract;

import java.util.List;

/**
 * 消息预处理结果
 *
 * @param text            用户文本（语音 ASR 后的文本、文件解析后的文本等）
 * @param multimodalParts 多模态内容（图片 base64、音频等）
 */
public record ProcessedInput(
        String text,
        List<MultimodalPart> multimodalParts
) {}
