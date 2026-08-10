package com.javaai.langchain4j;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class RedisConnectionTest {

    private static final String TEST_KEY = "test:spring:redis";

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void shouldWriteAndReadRedis() {
        try {
            // 写入字符串，并设置 1 分钟过期
            redisTemplate.opsForValue()
                    .set(TEST_KEY, "hello", Duration.ofMinutes(1));

            // 读取并验证
            String value = redisTemplate.opsForValue().get(TEST_KEY);

            assertEquals("hello", value);
            assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey(TEST_KEY)));
        } finally {
            // 测试结束后清理数据
            //redisTemplate.delete(TEST_KEY);
        }
    }
}