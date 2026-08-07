package com.youkeda.assistant.channel.wechat.account;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class WeChatAccountPageController {
    @GetMapping("/wechat/accounts")
    public String accountManager() {
        return "forward:/wechat-account-manager.html";
    }
}
