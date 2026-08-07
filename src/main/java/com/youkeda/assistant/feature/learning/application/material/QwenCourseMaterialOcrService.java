package com.youkeda.assistant.feature.learning.application.material;

import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialParseResult;
import com.youkeda.assistant.feature.learning.domain.CourseMaterialOcrResult;
import com.youkeda.assistant.feature.learning.domain.CourseMaterialReference;

/**
 * @deprecated since phase 2 — OCR implementation moved to
 * {@link com.youkeda.assistant.infrastructure.qwen.learning.QwenCourseMaterialOcrAdapter}.
 * Kept as a non-bean delegate for external callers still compiling against this type.
 * Will be removed once all callers migrate to {@link com.youkeda.assistant.feature.learning.port.CourseMaterialOcrPort}.
 */
@Deprecated
public final class QwenCourseMaterialOcrService
        implements CourseMaterialOcrService {

    private final CourseMaterialOcrService delegate;

    public QwenCourseMaterialOcrService(CourseMaterialOcrService delegate) {
        this.delegate = delegate;
    }

    @Override
    public CourseMaterialParseResult recognize(String fileId) {
        return delegate.recognize(fileId);
    }

    /** Direct port call without going through the old result type. */
    public CourseMaterialOcrResult recognize(CourseMaterialReference material) {
        if (delegate instanceof com.youkeda.assistant.feature.learning.port.CourseMaterialOcrPort port) {
            return port.recognize(material);
        }
        CourseMaterialParseResult result = delegate.recognize(material.materialId());
        return new CourseMaterialOcrResult(
                switch (result.status()) {
                    case TEXT_EXTRACTED -> CourseMaterialOcrResult.Status.EXTRACTED;
                    case FILE_NOT_FOUND -> CourseMaterialOcrResult.Status.FILE_NOT_FOUND;
                    case TEXT_EMPTY -> CourseMaterialOcrResult.Status.TEXT_EMPTY;
                },
                result.text(), "");
    }
}
