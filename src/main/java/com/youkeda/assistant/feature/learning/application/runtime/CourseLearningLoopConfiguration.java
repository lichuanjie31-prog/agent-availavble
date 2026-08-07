package com.youkeda.assistant.feature.learning.application.runtime;

import com.youkeda.assistant.feature.learning.domain.diagnosis.CourseWeaknessService;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialAgentLoop;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialChunkingService;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialFileStore;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialIndexWriter;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialIndexingService;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialInputValidator;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialOcrService;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialParsingService;
import com.youkeda.assistant.feature.learning.domain.material.CourseMaterialRetryPolicy;
import com.youkeda.assistant.feature.learning.application.material.CourseMaterialTextStore;
import com.youkeda.assistant.feature.learning.application.review.ExamSprintAgentLoop;
import com.youkeda.assistant.feature.learning.application.review.ExamSprintService;
import com.youkeda.assistant.feature.learning.application.review.WeeklyLearningReviewAgentLoop;
import com.youkeda.assistant.feature.learning.application.review.WeeklyLearningReviewService;
import com.youkeda.assistant.feature.learning.application.studyplan.DailyStudyTaskAgentLoop;
import com.youkeda.assistant.feature.learning.application.studyplan.DailyStudyTaskPlanner;
import com.youkeda.assistant.feature.learning.application.studyplan.PracticeResourceProvider;
import com.youkeda.assistant.platform.knowledge.rag.document.DocumentChunker;
import com.youkeda.assistant.platform.model.EmbeddingModelPort;
import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
@ConditionalOnProperty(
        prefix = "agent.loop.course-learning",
        name = "enabled",
        havingValue = "true"
)
public class CourseLearningLoopConfiguration {

    @Bean
    CourseMaterialInputValidator courseMaterialInputValidator() {
        return new CourseMaterialInputValidator();
    }

    @Bean
    CourseMaterialRetryPolicy courseMaterialRetryPolicy() {
        return new CourseMaterialRetryPolicy(3);
    }

    @Bean
    CourseMaterialParsingService courseMaterialParsingService(
            CourseMaterialFileStore fileStore,
            DocumentParserPort fileParseService
    ) {
        return new CourseMaterialParsingService(
                fileStore,
                fileParseService
        );
    }

    @Bean
    CourseMaterialChunkingService courseMaterialChunkingService(
            CourseMaterialTextStore textStore,
            DocumentChunker documentChunker
    ) {
        return new CourseMaterialChunkingService(
                textStore,
                documentChunker
        );
    }

    @Bean
    CourseMaterialIndexingService courseMaterialIndexingService(
            CourseMaterialChunkingService chunkingService,
            EmbeddingModelPort embeddingClient,
            CourseMaterialIndexWriter indexWriter
    ) {
        return new CourseMaterialIndexingService(
                chunkingService,
                embeddingClient,
                indexWriter
        );
    }

    @Bean
    CourseMaterialAgentLoop courseMaterialAgentLoop(
            CourseMaterialInputValidator validator,
            CourseMaterialParsingService parsingService,
            CourseMaterialOcrService ocrService,
            CourseMaterialTextStore textStore,
            CourseMaterialRetryPolicy retryPolicy,
            CourseMaterialIndexingService indexingService
    ) {
        return new CourseMaterialAgentLoop(
                validator,
                parsingService,
                ocrService,
                textStore,
                retryPolicy,
                indexingService
        );
    }

    @Bean
    CourseWeaknessService courseWeaknessService() {
        return new CourseWeaknessService();
    }

    @Bean
    DailyStudyTaskPlanner dailyStudyTaskPlanner() {
        return new DailyStudyTaskPlanner();
    }

    @Bean
    WeeklyLearningReviewService weeklyLearningReviewService() {
        return new WeeklyLearningReviewService();
    }

    @Bean
    ExamSprintService examSprintService() {
        return new ExamSprintService();
    }

    @Bean
    Clock courseLearningClock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    DailyStudyTaskAgentLoop dailyStudyTaskAgentLoop(
            CourseLearningDataSource dataSource,
            CourseWeaknessService weaknessService,
            DailyStudyTaskPlanner taskPlanner,
            PracticeResourceProvider resourceProvider,
            CourseLearningMessageSender sender,
            CourseLearningActivityRecorder activityRecorder,
            Clock courseLearningClock
    ) {
        return new DailyStudyTaskAgentLoop(
                dataSource,
                weaknessService,
                taskPlanner,
                resourceProvider,
                sender,
                activityRecorder,
                courseLearningClock
        );
    }

    @Bean
    WeeklyLearningReviewAgentLoop weeklyLearningReviewAgentLoop(
            CourseLearningDataSource dataSource,
            WeeklyLearningReviewService reviewService,
            CourseLearningMessageSender sender,
            CourseWeaknessService weaknessService,
            Clock courseLearningClock
    ) {
        return new WeeklyLearningReviewAgentLoop(
                dataSource,
                reviewService,
                sender,
                courseLearningClock,
                weaknessService
        );
    }

    @Bean
    ExamSprintAgentLoop examSprintAgentLoop(
            CourseLearningDataSource dataSource,
            CourseWeaknessService weaknessService,
            ExamSprintService sprintService,
            CourseLearningMessageSender sender,
            Clock courseLearningClock
    ) {
        return new ExamSprintAgentLoop(
                dataSource,
                weaknessService,
                sprintService,
                sender,
                courseLearningClock
        );
    }
}
