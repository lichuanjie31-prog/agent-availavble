package com.youkeda.assistant.infrastructure.http.auth;

import com.youkeda.assistant.infrastructure.persistence.auth.LoginAccountService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class AuthControllerTest {

    private final AuthController controller = new AuthController(mock(LoginAccountService.class));

    @Test
    void forwardsFriendlyLoginAndRegisterUrls() {
        assertEquals("forward:/login.html", controller.loginPage());
        assertEquals("forward:/register.html", controller.registerPage());
    }
}
