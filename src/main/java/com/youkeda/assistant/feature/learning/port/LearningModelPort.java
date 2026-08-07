package com.youkeda.assistant.feature.learning.port;

import com.youkeda.assistant.feature.learning.domain.LearningModelRequest;
import com.youkeda.assistant.feature.learning.domain.LearningModelResponse;

/** Provider-neutral language-model capability required by learning use cases. */
public interface LearningModelPort {
    LearningModelResponse generate(LearningModelRequest request);
}
