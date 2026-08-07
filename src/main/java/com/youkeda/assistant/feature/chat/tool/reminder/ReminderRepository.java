package com.youkeda.assistant.feature.chat.tool.reminder;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {
    Optional<Reminder> findByIdempotencyKey(String idempotencyKey);

    List<Reminder> findByUserIdAndStatusInOrderByTriggerTimeAsc(
            String userId, Collection<ReminderStatus> statuses);

    @Query("select r.id from Reminder r where r.status = 'SCHEDULED' "
            + "and r.triggerTime <= :now and (r.nextAttemptAt is null or r.nextAttemptAt <= :now) "
            + "order by r.triggerTime")
    List<Long> findDueIds(@Param("now") Instant now, Pageable pageable);

    @Modifying(clearAutomatically = true)
    @Query("update Reminder r set r.status = 'SENDING', r.claimedAt = :now, r.updatedAt = :now "
            + "where r.id = :id and r.status = 'SCHEDULED' and r.triggerTime <= :now "
            + "and (r.nextAttemptAt is null or r.nextAttemptAt <= :now)")
    int claim(@Param("id") Long id, @Param("now") Instant now);

    @Modifying(clearAutomatically = true)
    @Query("update Reminder r set r.status = 'SCHEDULED', r.claimedAt = null, r.updatedAt = :now "
            + "where r.status = 'SENDING' and r.claimedAt < :staleBefore")
    int recoverStale(@Param("staleBefore") Instant staleBefore, @Param("now") Instant now);
}
