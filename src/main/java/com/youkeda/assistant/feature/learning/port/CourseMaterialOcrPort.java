package com.youkeda.assistant.feature.learning.port;

import com.youkeda.assistant.feature.learning.domain.CourseMaterialOcrResult;
import com.youkeda.assistant.feature.learning.domain.CourseMaterialReference;

public interface CourseMaterialOcrPort {
    CourseMaterialOcrResult recognize(CourseMaterialReference material);
}
