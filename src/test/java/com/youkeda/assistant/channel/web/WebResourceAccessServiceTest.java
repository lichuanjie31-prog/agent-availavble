package com.youkeda.assistant.channel.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** WebResourceAccessService 和 WebPrincipal 的身份边界测试。 */
class WebResourceAccessServiceTest {

    private final WebResourceAccessService accessService = new WebResourceAccessService();

    @AfterEach
    void tearDown() {
        WebPrincipal.unbind();
        SecurityContextHolder.clearContext();
    }

    /* ---- ANONYMOUS ---- */

    @Test
    void anonymousCanAccessOwnOwnerId() {
        WebPrincipal.bind(new WebPrincipal(WebPrincipal.ANONYMOUS, "web-user-abc"));

        assertThatCode(() -> accessService.requireOwner("web-user-abc"))
                .doesNotThrowAnyException();
    }

    @Test
    void anonymousCannotAccessOtherOwnerId() {
        WebPrincipal.bind(new WebPrincipal(WebPrincipal.ANONYMOUS, "web-user-abc"));

        assertThatThrownBy(() -> accessService.requireOwner("web-user-xyz"))
                .isInstanceOf(WebResourceAccessException.class)
                .hasMessageContaining("无权访问")
                .extracting(e -> ((WebResourceAccessException) e).errorCode())
                .isEqualTo(WebResourceAccessService.WEB_RESOURCE_FORBIDDEN);
    }

    /* ---- USER (logged in) ---- */

    @Test
    void loggedInUserCanAccessOwnOwnerId() {
        WebPrincipal.bind(new WebPrincipal(WebPrincipal.USER, "alice"));

        assertThatCode(() -> accessService.requireOwner("alice"))
                .doesNotThrowAnyException();
    }

    @Test
    void loggedInUserCannotAccessOtherOwnerId() {
        WebPrincipal.bind(new WebPrincipal(WebPrincipal.USER, "alice"));

        assertThatThrownBy(() -> accessService.requireOwner("bob"))
                .isInstanceOf(WebResourceAccessException.class)
                .hasMessageContaining("无权访问")
                .extracting(e -> ((WebResourceAccessException) e).errorCode())
                .isEqualTo(WebResourceAccessService.WEB_RESOURCE_FORBIDDEN);
    }

    /* ---- Missing principal ---- */

    @Test
    void missingPrincipalThrowsAuthRequired() {
        assertThatThrownBy(() -> accessService.requireOwner("anyone"))
                .isInstanceOf(WebResourceAccessException.class)
                .hasMessageContaining("未认证")
                .extracting(e -> ((WebResourceAccessException) e).errorCode())
                .isEqualTo(WebResourceAccessService.WEB_AUTH_REQUIRED);
    }

    /* ---- WebPrincipal.resolve() boundary ---- */

    @Test
    void resolvePrefersSpringSecurityUserOverBrowserId() {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("alice", "password", "ROLE_USER"));

        WebPrincipal principal = WebPrincipal.resolve("browser-user-123");

        assertThat(principal.type()).isEqualTo(WebPrincipal.USER);
        assertThat(principal.ownerId()).isEqualTo("alice");
    }

    @Test
    void resolveReturnsAnonymousWithUniqueFallbackWhenNoAuth() {
        WebPrincipal p1 = WebPrincipal.resolve(null);
        WebPrincipal p2 = WebPrincipal.resolve("");

        assertThat(p1.type()).isEqualTo(WebPrincipal.ANONYMOUS);
        assertThat(p1.ownerId()).startsWith("web-user-");
        assertThat(p2.type()).isEqualTo(WebPrincipal.ANONYMOUS);
        assertThat(p2.ownerId()).startsWith("web-user-");
        // Each anonymous fallback generates a unique UUID
        assertThat(p1.ownerId()).isNotEqualTo(p2.ownerId());
    }

    @Test
    void resolveReturnsAnonymousWithBrowserIdWhenNoAuth() {
        WebPrincipal principal = WebPrincipal.resolve("browser-user-123");

        assertThat(principal.type()).isEqualTo(WebPrincipal.ANONYMOUS);
        assertThat(principal.ownerId()).isEqualTo("browser-user-123");
    }
}
