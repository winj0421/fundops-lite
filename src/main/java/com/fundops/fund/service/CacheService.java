package com.fundops.fund.service;

import com.fundops.common.metrics.MetricsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

// 缓存通用能力：Cache Aside 读写、空值缓存（防穿透）、互斥锁（防击穿）、TTL 随机偏移（防雪崩）、异常降级与熔断
@Service
public class CacheService {

    private static final Logger log = LoggerFactory.getLogger(CacheService.class);

    // 空值标记：数据库也不存在的 key，缓存一个特殊值，避免同一无效请求反复打到数据库
    public static final String NULL_VALUE = "__NULL__";

    private static final Duration NULL_TTL = Duration.ofSeconds(60);

    // 基础过期时间 10 分钟，再加 0~120 秒随机偏移，避免大量 key 同时失效
    private static final long BASE_TTL_SECONDS = 600;
    private static final long TTL_JITTER_SECONDS = 120;

    // 熔断窗口：Redis 出现一次异常后，这段时间内直接降级，不再反复等待超时
    private static final long UNAVAILABLE_COOLDOWN_MILLIS = 5_000L;

    private final RedisTemplate<String, Object> redisTemplate;
    private final MetricsService metricsService;

    // 值为 0 表示当前可用；大于 0 表示在该时间戳之前直接降级
    private final AtomicLong unavailableUntil = new AtomicLong(0);

    public CacheService(RedisTemplate<String, Object> redisTemplate, MetricsService metricsService) {
        this.redisTemplate = redisTemplate;
        this.metricsService = metricsService;
    }

    // 读取缓存，区分 命中 / 空值命中 / 未命中；Redis 异常时按未命中处理，降级查数据库
    public CacheResult get(String key) {
        if (!isRedisAvailable()) {
            metricsService.recordCacheMiss();
            return CacheResult.miss();
        }
        try {
            Object value = redisTemplate.opsForValue().get(key);

            if (value == null) {
                metricsService.recordCacheMiss();
                return CacheResult.miss();
            }
            if (NULL_VALUE.equals(value)) {
                metricsService.recordCacheHit();
                return CacheResult.nullHit();
            }
            metricsService.recordCacheHit();
            return CacheResult.hit(value);
        } catch (Exception e) {
            markUnavailable(e);
            metricsService.recordCacheMiss();
            return CacheResult.miss();
        }
    }

    public void put(String key, Object value) {
        if (!isRedisAvailable()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, value, randomTtl());
        } catch (Exception e) {
            markUnavailable(e);
        }
    }

    public void putNull(String key) {
        if (!isRedisAvailable()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, NULL_VALUE, NULL_TTL);
        } catch (Exception e) {
            markUnavailable(e);
        }
    }

    public boolean tryLock(String key, Duration ttl) {
        if (!isRedisAvailable()) {
            // Redis 不可用时不加锁，直接放行，由数据库查询兜底
            return true;
        }
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, "1", ttl));
        } catch (Exception e) {
            markUnavailable(e);
            return true;
        }
    }

    public void unlock(String key) {
        if (!isRedisAvailable()) {
            return;
        }
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            markUnavailable(e);
        }
    }

    private boolean isRedisAvailable() {
        return System.currentTimeMillis() >= unavailableUntil.get();
    }

    // 标记 Redis 不可用，在冷却窗口内所有缓存操作直接降级
    private void markUnavailable(Exception e) {
        long until = System.currentTimeMillis() + UNAVAILABLE_COOLDOWN_MILLIS;
        boolean firstFailure = unavailableUntil.getAndSet(until) < System.currentTimeMillis();
        if (firstFailure) {
            log.warn("Redis 不可用，{} 秒内直接降级查询数据库，key 操作失败原因: {}",
                    UNAVAILABLE_COOLDOWN_MILLIS / 1000, e.getMessage());
        }
    }

    private Duration randomTtl() {
        long seconds = BASE_TTL_SECONDS
                + ThreadLocalRandom.current().nextLong(TTL_JITTER_SECONDS + 1);
        return Duration.ofSeconds(seconds);
    }

    public record CacheResult(Object value, State state) {

        public enum State {
            HIT, NULL_HIT, MISS
        }

        static CacheResult hit(Object value) {
            return new CacheResult(value, State.HIT);
        }

        static CacheResult nullHit() {
            return new CacheResult(null, State.NULL_HIT);
        }

        static CacheResult miss() {
            return new CacheResult(null, State.MISS);
        }

        public boolean isHit() {
            return state == State.HIT;
        }

        public boolean isNullHit() {
            return state == State.NULL_HIT;
        }
    }
}
