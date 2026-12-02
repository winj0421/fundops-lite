package com.fundops.order.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

// 简化版 Redis 分布式锁：SET NX EX 抢锁 + Lua 脚本安全释放（校验持有者，避免误删别人的锁）
@Service
public class RedisLockService {

    private static final Logger log = LoggerFactory.getLogger(RedisLockService.class);

    // 只有锁的持有者（value 与自己的 token 一致）才能删除锁
    private static final String UNLOCK_SCRIPT = """
            if redis.call('get', KEYS[1]) == ARGV[1] then
                return redis.call('del', KEYS[1])
            else
                return 0
            end
            """;

    // 降级标记：Redis 不可用时返回该值，表示未真正加锁，业务照常执行
    public static final String DEGRADED_TOKEN = "DEGRADED";

    private final StringRedisTemplate stringRedisTemplate;
    private final DefaultRedisScript<Long> unlockScript;

    public RedisLockService(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.unlockScript = new DefaultRedisScript<>(UNLOCK_SCRIPT, Long.class);
    }

    // 返回加锁 token 表示成功；返回 null 表示锁被其他请求持有；返回 DEGRADED_TOKEN 表示 Redis 不可用
    public String tryLock(String key, Duration ttl) {
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(key, token, ttl);
            return Boolean.TRUE.equals(acquired) ? token : null;
        } catch (Exception e) {
            log.warn("获取分布式锁失败，降级为不加锁执行: key={}, 原因={}", key, e.getMessage());
            return DEGRADED_TOKEN;
        }
    }

    public void unlock(String key, String token) {
        if (token == null || DEGRADED_TOKEN.equals(token)) {
            return;
        }
        try {
            stringRedisTemplate.execute(unlockScript, Collections.singletonList(key), token);
        } catch (Exception e) {
            log.warn("释放分布式锁失败，等待 TTL 自动过期: key={}, 原因={}", key, e.getMessage());
        }
    }
}
