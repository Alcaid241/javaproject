/** 文件职责：集中声明对应模块的 Spring Bean 和运行参数。 */
package com.javaai.langchain4j.agent.resilience;

import java.util.concurrent.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SkillResilienceConfig {
  @Bean(destroyMethod = "shutdown")
  public ExecutorService skillExecutionExecutor() {
    return new ThreadPoolExecutor(
        4,
        8,
        60,
        TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(100),
        new ThreadPoolExecutor.AbortPolicy());
  }

  @Bean(destroyMethod = "shutdown")
  public ExecutorService agentTaskExecutor() {
    return new ThreadPoolExecutor(
        2,
        4,
        60,
        TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(100),
        new ThreadPoolExecutor.AbortPolicy());
  }

  @Bean(destroyMethod = "shutdown")
  public ExecutorService contextCompressionExecutor() {
    return new ThreadPoolExecutor(
        1,
        2,
        60,
        TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(50),
        new ThreadPoolExecutor.AbortPolicy());
  }

  @Bean(destroyMethod = "shutdown")
  public ExecutorService contextCompressionModelExecutor() {
    return new ThreadPoolExecutor(
        1,
        1,
        60,
        TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(20),
        new ThreadPoolExecutor.AbortPolicy());
  }
}
