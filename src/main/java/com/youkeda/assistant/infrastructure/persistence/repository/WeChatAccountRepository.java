package com.youkeda.assistant.infrastructure.persistence.repository;

import com.youkeda.assistant.channel.wechat.message.model.WeChatAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WeChatAccountRepository extends JpaRepository<WeChatAccount, String> {
    List<WeChatAccount> findByEnabledTrueOrderByCreatedAtAsc();
    Optional<WeChatAccount> findByBotId(String botId);
    long countByEnabledTrue();
}
