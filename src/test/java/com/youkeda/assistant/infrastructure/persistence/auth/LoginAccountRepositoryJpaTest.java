package com.youkeda.assistant.infrastructure.persistence.auth;

import com.youkeda.assistant.TestJpaConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@ContextConfiguration(classes = TestJpaConfiguration.class)
class LoginAccountRepositoryJpaTest {

    @Autowired
    private LoginAccountRepository repository;

    @Test
    void persistsAccountInDedicatedTable() {
        repository.saveAndFlush(new LoginAccount("demo@example.com", "hash", Instant.now()));

        assertTrue(repository.existsByUsername("demo@example.com"));
        assertEquals("hash", repository.findByUsername("demo@example.com")
                .orElseThrow().getPasswordHash());
    }
}
