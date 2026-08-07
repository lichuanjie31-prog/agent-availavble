package com.youkeda.assistant.infrastructure.http.knowledge;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 提供知识库可视化管理页面的入口。 */
@Controller
public class KnowledgePageController {
    /** 将受 Spring Security 保护的页面地址转发到静态管理页面。 */
    @GetMapping("/knowledge")
    public String page() {
        return "forward:/knowledge-manager.html";
    }
}
