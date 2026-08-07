package com.youkeda.assistant.infrastructure.http.auth;

import com.youkeda.assistant.infrastructure.persistence.auth.LoginAccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.net.URI;
import java.util.Locale;
import java.util.Map;

@Controller
public class AuthController {

    private final LoginAccountService accountService;

    public AuthController(LoginAccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/login")
    public String loginPage() {
        return "forward:/login.html";
    }

    @GetMapping("/register")
    public String registerPage() {
        return "forward:/register.html";
    }

    @PostMapping("/api/auth/register")
    public ResponseEntity<Map<String, String>> register(@Valid @RequestBody RegisterRequest request) {
        accountService.register(request.username(), request.password());
        return ResponseEntity.created(URI.create("/knowledge"))
                .body(Map.of("username", request.username().strip().toLowerCase(Locale.ROOT)));
    }

    @ExceptionHandler(LoginAccountService.DuplicateAccountException.class)
    ResponseEntity<ProblemDetail> duplicateAccount() {
        return problem(HttpStatus.CONFLICT, "该账号已注册");
    }

    @ExceptionHandler(LoginAccountService.InvalidPasswordException.class)
    ResponseEntity<ProblemDetail> invalidPassword() {
        return problem(HttpStatus.BAD_REQUEST, "密码需要至少 8 个字符，且不能超过 72 字节");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> invalidRequest(MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult().getAllErrors().getFirst().getDefaultMessage();
        return problem(HttpStatus.BAD_REQUEST, detail);
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        return ResponseEntity.status(status).body(problem);
    }
}
