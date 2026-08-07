package com.youkeda.assistant.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.core.env.Environment;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "com.youkeda")
@EntityScan(basePackages = "com.youkeda.assistant")
@EnableJpaRepositories(basePackages = "com.youkeda.assistant")
public class AgentApplication {

    private static final Logger log = LoggerFactory.getLogger(AgentApplication.class);

    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(AgentApplication.class);
        app.run(args);

        // 获取端口号
        String port = System.getProperty("server.port", "8080");

        log.info("══════════════════════════════════════════════════════════════");
        log.info("🚀 AI 助手工作台启动成功！");
        log.info("══════════════════════════════════════════════════════════════");
        log.info("📱 Web 端入口地址：     http://localhost:{}/web-chat.html", port);
        log.info("🔧 微信账号管理页面：   http://localhost:{}/wechat/accounts", port);
        log.info("📚 知识库管理页面：     http://localhost:{}/knowledge", port);
        log.info("══════════════════════════════════════════════════════════════");
    }

}

// 代码佛像，供奉此注释，程序运行一路畅通
// 无编译报错、无运行异常、无隐性bug
// 接口不抛空指针，循环不越界，并发不死锁
// 数据库连接稳定，事务正常提交，日志不乱打
// 需求不改，线上平稳，测试一次过
//                            _ooOoo_
//                           o8888888o
//                           88" . "88
//                           (| -_- |)
//                            O\ = /O
//                        ____/`---'\____
//                      .   ' \\| |// `.
//                       / \\|||  :  |||// \
//                     / _||||| -:- |||||- \
//                       |   | \\\  -  /// |   |
//                       | \_|  ''\---/''  |   |
//                       \ .-\__ `-` ___/-. /
//                     ___`. .' /--.--\ `. . __
//                  ."" '< `.___\_<|>_/___.' >'"".
//                 | | :  `- \`.;`\ _ /`;.`/ - ` : | |
//                 \  \ `-.   \_ __\ /__ _/   .-` /  /
//          ======`-.____`-.___\_____/___.-`____.-'======
//                            `=---='
//
//                佛祖保佑       永无BUG       永不修改
