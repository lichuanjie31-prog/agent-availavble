package com.youkeda.assistant.infrastructure.persistence.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;

@Service
public class LoginAccountService implements UserDetailsService {

    private static final int BCRYPT_MAX_BYTES = 72;
    private final LoginAccountRepository repository;
    private final PasswordEncoder passwordEncoder;

    public LoginAccountService(LoginAccountRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public LoginAccount register(String rawUsername, String rawPassword) {
        String username = normalize(rawUsername);
        validatePassword(rawPassword);
        if (repository.existsByUsername(username)) {
            throw new DuplicateAccountException();
        }
        try {
            return repository.saveAndFlush(new LoginAccount(
                    username, passwordEncoder.encode(rawPassword), Instant.now()));
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateAccountException();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String rawUsername) {
        String username = normalize(rawUsername);
        LoginAccount account = repository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("账号或密码错误"));
        return User.withUsername(account.getUsername())
                .password(account.getPasswordHash())
                .roles("USER")
                .build();
    }

    private String normalize(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new InvalidPasswordException();
        }
    }

    public static final class DuplicateAccountException extends RuntimeException {
    }

    public static final class InvalidPasswordException extends RuntimeException {
    }
}
