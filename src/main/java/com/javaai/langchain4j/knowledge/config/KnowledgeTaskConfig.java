/** 文件职责：集中声明对应模块的 Spring Bean 和运行参数。 */
package com.javaai.langchain4j.knowledge.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
@EnableScheduling
public class KnowledgeTaskConfig {

  @Bean("knowledgeTaskExecutor")
  public Executor knowledgeTaskExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(1);
    executor.setMaxPoolSize(2);
    executor.setQueueCapacity(50);
    executor.setThreadNamePrefix("knowledge-ingest-");
    executor.initialize();
    return executor;
  }

  @Bean("knowledgeChunkExecutor")
  public Executor knowledgeChunkExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(3);
    executor.setMaxPoolSize(3);
    executor.setQueueCapacity(100);
    executor.setThreadNamePrefix("knowledge-chunk-");
    executor.initialize();
    return executor;
  }

}
