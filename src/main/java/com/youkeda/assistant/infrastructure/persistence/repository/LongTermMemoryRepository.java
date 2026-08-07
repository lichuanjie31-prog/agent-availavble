package com.youkeda.assistant.infrastructure.persistence.repository;

import com.youkeda.assistant.platform.memory.conversation.model.LongTermMemory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface LongTermMemoryRepository extends JpaRepository<LongTermMemory, Long> {
    Optional<LongTermMemory> findFirstByUserIdAndMemoryKeyAndActiveTrueOrderByUpdatedAtDesc(
            String userId, String memoryKey);
    Optional<LongTermMemory> findFirstByUserIdAndCategoryAndMemoryKeyAndActiveTrueOrderByUpdatedAtDesc(
            String userId, String category, String memoryKey);
    List<LongTermMemory> findTop10ByUserIdAndActiveTrueAndExpiresAtAfterOrderByUpdatedAtDesc(
            String userId, LocalDateTime now);

    @Query("select m from LongTermMemory m where m.userId = :userId and m.active = true "
            + "and (m.expiresAt is null or m.expiresAt > :now) order by m.updatedAt desc")
    List<LongTermMemory> findActiveForUser(@Param("userId") String userId,
                                            @Param("now") LocalDateTime now,
                                            org.springframework.data.domain.Pageable pageable);

    @Modifying
    @Query("update LongTermMemory m set m.category = 'PREFERENCE' "
            + "where m.category is null and m.memoryKey in ('favorite_poet', 'preference')")
    int migrateLegacyPreferences();

    @Modifying
    @Query("update LongTermMemory m set m.category = 'OTHER' where m.category is null")
    int migrateOtherLegacyMemories();
}
