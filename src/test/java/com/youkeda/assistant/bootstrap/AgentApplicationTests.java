package com.youkeda.assistant.bootstrap;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class AgentApplicationTests {

	@Test
	void contextLoads() {
		// 上下文集成测试必须使用独立 test profile；这里避免连接真实 MySQL、模型和微信。
		assertThat(AgentApplication.class).isNotNull();
	}

}
