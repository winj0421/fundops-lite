package com.fundops.order.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

// 简化版固定窗口限流：INCR 计数 + 首次计数时设置过期时间
@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);

    private final StringRedisTemplate stringRedisTemplate;

    public RateLimitService(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    // 在 window 窗口内最多允许 limit 次；Redis 异常时放行，避免限流组件故障导致业务不可用
    public boolean tryAcquire(String key, int limit, Duration window) {
        try {
            Long count = stringRedisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                stringRedisTemplate.expire(key, window);
            }
            return count == null || count <= limit;
        } catch (Exception e) {
            log.warn("限流检查失败，放行请求: key={}, 原因={}", key, e.getMessage());
            return true;
        }
    }
}
