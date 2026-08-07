package com.youkeda.assistant;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * JPA 切片测试共享的最小引导配置。
 *
 * <p>AgentApplication 位于 com.youkeda.assistant.bootstrap 平行子包，
 * @DataJpaTest 无法从测试包向上自动发现 @SpringBootConfiguration，
 * 且其组件扫描基包不覆盖 Repository 所在包，因此提供独立测试配置。</p>
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@EntityScan(basePackages = "com.youkeda.assistant")
@EnableJpaRepositories(basePackages = "com.youkeda.assistant")
public class TestJpaConfiguration {
}
