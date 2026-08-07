package com.youkeda.assistant.channel.wechat.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class WeChatAccountStartupLogger {

    private static final Logger log = LoggerFactory.getLogger(WeChatAccountStartupLogger.class);

    @EventListener(ApplicationReadyEvent.class)
    public void printAccountManagerAddress(ApplicationReadyEvent event) {
        Environment environment = event.getApplicationContext().getEnvironment();
        String port = environment.getProperty("local.server.port",
                environment.getProperty("server.port", "8080"));

        log.info("\u7ba1\u7406\u8d26\u53f7\u8bf7\u8bbf\u95ee\uff1ahttp://localhost:{}/wechat/accounts", port);
        log.info("\u77e5\u8bc6\u5e93\u7ba1\u7406\u8bf7\u8bbf\u95ee\uff1ahttp://localhost:{}/knowledge", port);
        log.info("Web \u7aef\u804a\u5929\u8bf7\u8bbf\u95ee\uff08\u9700\u5148\u767b\u5f55\uff09\uff1ahttp://localhost:{}/web-chat.html", port);
    }
}
