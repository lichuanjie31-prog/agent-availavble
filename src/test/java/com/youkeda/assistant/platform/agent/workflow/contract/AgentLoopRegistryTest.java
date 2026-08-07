package com.youkeda.assistant.platform.agent.workflow.contract;

import com.youkeda.assistant.feature.briefing.collection.BriefingCollector;
import com.youkeda.assistant.feature.briefing.graph.SmartBriefingAgentLoop;
import com.youkeda.assistant.platform.agent.runtime.task.AgentTaskService;
import com.youkeda.assistant.platform.agent.trace.AgentTraceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentLoopRegistryTest {

    @Test
    void discoversLoopsById() {
        AgentLoop loop = loop("daily_briefing");
        AgentLoopRegistry registry = new AgentLoopRegistry(List.of(loop));

        assertEquals(loop, registry.getRequired("daily_briefing"));
        assertTrue(registry.find("missing").isEmpty());
    }

    @Test
    void rejectsDuplicateIds() {
        assertThrows(IllegalStateException.class,
                () -> new AgentLoopRegistry(List.of(loop("planner"), loop("planner"))));
    }

    @Test
    void rejectsIdsThatIncreaseNamingConflicts() {
        assertThrows(IllegalArgumentException.class,
                () -> new AgentLoopRegistry(List.of(loop("DailyBriefing"))));
    }

    @Test
    void keepsProductionFilesWithinThreeHundredLines() throws IOException {
        List<String> oversizedFiles = new ArrayList<>();
        Path root = Path.of("src/main/java/com/youkeda/assistant");
        try (var paths = Files.walk(root)) {
            for (Path path : paths
                    .filter(file -> file.toString().endsWith(".java"))
                    .filter(AgentLoopRegistryTest::isAgentLoopProductionFile)
                    .toList()) {
                int lineCount = Files.readAllLines(path).size();
                if (lineCount > 300) {
                    oversizedFiles.add(path + ": " + lineCount + " 行");
                }
            }
        }

        assertTrue(oversizedFiles.isEmpty(),
                "Agent Loop 生产文件超过 300 行：" + oversizedFiles);
    }

    private static boolean isAgentLoopProductionFile(Path path) {
        String normalized = path.toString().replace('\\', '/');
        return normalized.endsWith("AgentLoop.java")
                || normalized.contains("/platform/agent/runtime/internal/")
                || normalized.contains("/platform/agent/workflow/engine/");
    }

    @Test
    void keepsBriefingSubpackagesBetweenTwoAndFourFiles() throws IOException {
        Path briefingRoot = Path.of(
                "src/main/java/com/youkeda/assistant/feature/briefing");
        assertSubpackageSize(briefingRoot, "智能简报");
    }

    @Test
    void keepsRuntimeSubpackagesBetweenTwoAndFourFiles() throws IOException {
        assertPackageSize(Path.of(
                "src/main/java/com/youkeda/assistant/platform/agent/checkpoint"),
                "checkpoint");
        assertPackageSize(Path.of(
                "src/main/java/com/youkeda/assistant/platform/agent/workflow/engine"),
                "engine");
        assertPackageSize(Path.of(
                "src/main/java/com/youkeda/assistant/platform/agent/runtime/task"),
                "task");
    }

    private static void assertPackageSize(Path directory, String packageName)
            throws IOException {
        long javaFileCount;
        try (var files = Files.list(directory)) {
            javaFileCount = files.filter(file -> file.toString().endsWith(".java")).count();
        }
        assertTrue(javaFileCount >= 2 && javaFileCount <= 4,
                "Agent Loop 子包应包含 2 到 4 个 Java 文件：["
                        + packageName + ": " + javaFileCount + " 个文件]");
    }

    private static void assertSubpackageSize(Path root, String areaName) throws IOException {
        List<String> invalidPackages = new ArrayList<>();
        try (var directories = Files.list(root)) {
            for (Path directory : directories.filter(Files::isDirectory).toList()) {
                long javaFileCount;
                try (var files = Files.list(directory)) {
                    javaFileCount = files
                            .filter(file -> file.toString().endsWith(".java"))
                            .count();
                }
                if (javaFileCount < 2 || javaFileCount > 4) {
                    invalidPackages.add(directory.getFileName() + ": " + javaFileCount + " 个文件");
                }
            }
        }

        assertTrue(invalidPackages.isEmpty(),
                areaName + "子包应包含 2 到 4 个 Java 文件：" + invalidPackages);
    }

    @Test
    void marksSpringConstructorWhenBriefingComponentHasMultipleConstructors() {
        assertAutowiredConstructor(SmartBriefingAgentLoop.class);
        assertAutowiredConstructor(BriefingCollector.class);
        assertAutowiredConstructor(AgentTaskService.class);
        assertAutowiredConstructor(AgentTraceService.class);
    }

    private static void assertAutowiredConstructor(Class<?> componentType) {
        boolean hasAutowiredConstructor = Arrays.stream(componentType.getDeclaredConstructors())
                .anyMatch(constructor -> constructor.isAnnotationPresent(Autowired.class));
        assertTrue(hasAutowiredConstructor,
                componentType.getSimpleName() + " 的生产构造器需要标注 @Autowired");
    }

    private static AgentLoop loop(String id) {
        return new AgentLoop() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public AgentLoopResult execute(AgentLoopContext context) {
                return AgentLoopResult.completed(context.input());
            }
        };
    }
}
