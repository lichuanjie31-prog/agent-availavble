package com.youkeda.assistant.feature.learning;

import com.youkeda.assistant.feature.learning.domain.CourseMaterialOcrResult;
import com.youkeda.assistant.feature.learning.domain.CourseMaterialReference;
import com.youkeda.assistant.feature.learning.domain.LearningMessage;
import com.youkeda.assistant.feature.learning.domain.LearningModelRequest;
import com.youkeda.assistant.feature.learning.domain.LearningModelResponse;
import com.youkeda.assistant.feature.learning.port.CourseMaterialOcrPort;
import com.youkeda.assistant.feature.learning.port.LearningMessagePort;
import com.youkeda.assistant.feature.learning.port.LearningModelPort;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LearningPortsTest {
    @Test
    void fakePortsSupportUseCaseUnitTestsWithoutFrameworks() {
        AtomicReference<LearningMessage> delivered = new AtomicReference<>();
        LearningMessagePort messages = message -> {
            delivered.set(message);
            return LearningMessagePort.DeliveryResult.delivered();
        };
        LearningModelPort model = request -> new LearningModelResponse(
                "result:" + request.purpose());
        CourseMaterialOcrPort ocr = material -> new CourseMaterialOcrResult(
                CourseMaterialOcrResult.Status.EXTRACTED, material.materialId(), "");

        LearningMessage message = new LearningMessage("user-1",
                LearningMessage.MessageType.REMINDER, "study", "key-1");
        messages.send(message);

        assertEquals(message, delivered.get());
        assertEquals("result:PLAN_GENERATION", model.generate(new LearningModelRequest(
                LearningModelRequest.Purpose.PLAN_GENERATION, "plan")).content());
        assertEquals("material-1", ocr.recognize(new CourseMaterialReference(
                "material-1", "course-1", "notes.pdf", "application/pdf")).text());
    }
}
