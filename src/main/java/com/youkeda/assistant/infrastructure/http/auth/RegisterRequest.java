package com.youkeda.assistant.infrastructure.http.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "请输入账号")
        @Size(min = 4, max = 100, message = "账号长度需要为 4 到 100 个字符")
        @Pattern(regexp = "\\S+", message = "账号不能包含空格")
        String username,
        @NotBlank(message = "请输入密码")
        @Size(min = 8, max = 72, message = "密码长度需要为 8 到 72 个字符")
        String password) {
}
