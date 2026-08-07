package com.youkeda.assistant.infrastructure.persistence.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LoginAccountRepository extends JpaRepository<LoginAccount, Long> {
    Optional<LoginAccount> findByUsername(String username);

    boolean existsByUsername(String username);
}
