package com.youkeda.assistant.infrastructure.persistence.memory.longterm;

import com.youkeda.assistant.infrastructure.persistence.repository.LongTermMemoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class MemoryMigration implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(MemoryMigration.class);
    private final LongTermMemoryRepository repository;

    public MemoryMigration(LongTermMemoryRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int preferences = repository.migrateLegacyPreferences();
        int others = repository.migrateOtherLegacyMemories();
        if (preferences + others > 0) {
            log.info("长期记忆旧数据迁移完成: preferences={}, others={}", preferences, others);
        }
    }
}
