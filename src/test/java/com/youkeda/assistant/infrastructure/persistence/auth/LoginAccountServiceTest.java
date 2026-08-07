package com.youkeda.assistant.infrastructure.persistence.auth;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LoginAccountServiceTest {

    private final LoginAccountRepository repository = mock(LoginAccountRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final LoginAccountService service = new LoginAccountService(repository, encoder);

    @Test
    void normalizesAccountAndStoresOnlyPasswordHash() {
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        LoginAccount account = service.register("  Demo@Example.COM  ", "password123");

        assertEquals("demo@example.com", account.getUsername());
        assertNotEquals("password123", account.getPasswordHash());
        assertTrue(encoder.matches("password123", account.getPasswordHash()));
        verify(repository).existsByUsername("demo@example.com");
    }

    @Test
    void rejectsDuplicateAccount() {
        when(repository.existsByUsername("demo")).thenReturn(true);

        assertThrows(LoginAccountService.DuplicateAccountException.class,
                () -> service.register("DEMO", "password123"));
    }

    @Test
    void rejectsPasswordBeyondBcryptByteLimit() {
        String oversizedPassword = "密".repeat(25);

        assertThrows(LoginAccountService.InvalidPasswordException.class,
                () -> service.register("demo", oversizedPassword));
    }

    @Test
    void loadsNormalizedAccountForSpringSecurity() {
        String hash = encoder.encode("password123");
        when(repository.findByUsername("demo@example.com"))
                .thenReturn(Optional.of(new LoginAccount("demo@example.com", hash, Instant.now())));

        var details = service.loadUserByUsername(" Demo@Example.com ");

        assertEquals("demo@example.com", details.getUsername());
        assertEquals(hash, details.getPassword());
    }
}
