package com.youkeda.assistant.channel.web.task;

import com.youkeda.assistant.channel.web.WebPrincipal;
import com.youkeda.assistant.channel.web.WebResourceAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** WebUsageService 匿名额度测试。 */
class WebUsageServiceTest {

    private final WebUsageService service = new WebUsageService(3);

    @AfterEach
    void tearDown() {
        WebPrincipal.unbind();
    }

    /* ---- 登录用户不受匿名额度限制 ---- */

    @Test
    void loggedInUserBypassesQuota() {
        WebPrincipal principal = new WebPrincipal(WebPrincipal.USER, "alice");

        // 远超匿名限额也不受影响
        for (int i = 0; i < 100; i++) {
            service.checkAndConsume(principal);
        }

        WebUsageService.UsageSnapshot snapshot = service.usage(principal);
        assertThat(snapshot.mode()).isEqualTo("USER");
        assertThat(snapshot.remainingMessages()).isEqualTo(-1);
        assertThat(snapshot.loginRequired()).isFalse();
    }

    /* ---- 匿名用户额度扣减 ---- */

    @Test
    void anonymousUserConsumesQuota() {
        WebPrincipal principal = new WebPrincipal(WebPrincipal.ANONYMOUS, "web-user-1");

        service.checkAndConsume(principal);

        WebUsageService.UsageSnapshot snapshot = service.usage(principal);
        assertThat(snapshot.mode()).isEqualTo("ANONYMOUS");
        assertThat(snapshot.remainingMessages()).isEqualTo(2);
        assertThat(snapshot.loginRequired()).isFalse();
    }

    @Test
    void anonymousUserCanConsumeUpToLimit() {
        WebPrincipal principal = new WebPrincipal(WebPrincipal.ANONYMOUS, "web-user-2");

        service.checkAndConsume(principal);
        service.checkAndConsume(principal);
        service.checkAndConsume(principal);

        WebUsageService.UsageSnapshot snapshot = service.usage(principal);
        assertThat(snapshot.remainingMessages()).isEqualTo(0);
        assertThat(snapshot.loginRequired()).isTrue();
    }

    @Test
    void anonymousUserExceedingLimitThrowsUsageExceeded() {
        WebPrincipal principal = new WebPrincipal(WebPrincipal.ANONYMOUS, "web-user-3");

        service.checkAndConsume(principal);
        service.checkAndConsume(principal);
        service.checkAndConsume(principal);

        assertThatThrownBy(() -> service.checkAndConsume(principal))
                .isInstanceOf(WebResourceAccessException.class)
                .hasMessageContaining("额度已用完")
                .extracting(e -> ((WebResourceAccessException) e).errorCode())
                .isEqualTo("USAGE_EXCEEDED");
    }

    /* ---- 不同匿名用户独立计数 ---- */

    @Test
    void differentAnonymousUsersHaveSeparateQuota() {
        WebPrincipal user1 = new WebPrincipal(WebPrincipal.ANONYMOUS, "web-user-a");
        WebPrincipal user2 = new WebPrincipal(WebPrincipal.ANONYMOUS, "web-user-b");

        service.checkAndConsume(user1);
        service.checkAndConsume(user1);
        service.checkAndConsume(user1);

        // user1 已耗尽
        assertThatThrownBy(() -> service.checkAndConsume(user1))
                .isInstanceOf(WebResourceAccessException.class);

        // user2 仍有额度
        assertThatCode(() -> service.checkAndConsume(user2)).doesNotThrowAnyException();
        assertThat(service.usage(user2).remainingMessages()).isEqualTo(2);
    }

    /* ---- 新匿名用户初始状态 ---- */

    @Test
    void newAnonymousUserHasFullQuota() {
        WebPrincipal principal = new WebPrincipal(WebPrincipal.ANONYMOUS, "web-user-new");

        WebUsageService.UsageSnapshot snapshot = service.usage(principal);
        assertThat(snapshot.remainingMessages()).isEqualTo(3);
        assertThat(snapshot.loginRequired()).isFalse();
    }
}
