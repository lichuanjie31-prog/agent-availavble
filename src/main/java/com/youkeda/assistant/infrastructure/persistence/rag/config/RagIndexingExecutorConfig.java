package com.youkeda.assistant.infrastructure.persistence.rag.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * 文档索引任务线程池配置。
 *
 * <p>固定两个工作线程，既允许多个文档并行处理，又避免瞬间向
 * 向量模型发送过多请求。队列用于吸收短时间内连续上传的文件。</p>
 */
@Configuration
public class RagIndexingExecutorConfig {
    /** 创建专用于文件解析和向量化的有界线程池。 */
    @Bean("ragIndexingExecutor")
    public Executor ragIndexingExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(20);
        executor.setThreadNamePrefix("rag-index-");
        executor.initialize();
        return executor;
    }
}
