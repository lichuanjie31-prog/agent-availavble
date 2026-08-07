package com.youkeda.assistant.channel.wechat;

import com.youkeda.assistant.channel.wechat.client.WeChatClientManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 应用启动后恢复数据库中所有启用的微信账号。 */
@Component
public class WeChatBotRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(WeChatBotRunner.class);
    private final WeChatClientManager clientManager;

    public WeChatBotRunner(WeChatClientManager clientManager) {
        this.clientManager = clientManager;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("开始恢复已保存的微信账号");
        clientManager.restoreAll();
    }
}
