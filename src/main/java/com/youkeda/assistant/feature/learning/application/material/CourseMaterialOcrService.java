package com.youkeda.assistant.feature.learning.application.material;

import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialParseResult;

/**
 * @deprecated since phase 2 — replaced by
 * {@link com.youkeda.assistant.feature.learning.port.CourseMaterialOcrPort}.
 * The implementation now lives in {@code infrastructure.qwen.learning}.
 */
@Deprecated
public interface CourseMaterialOcrService {

    CourseMaterialParseResult recognize(String fileId);
}
