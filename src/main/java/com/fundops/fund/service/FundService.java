package com.fundops.fund.service;

import java.time.Duration;
import java.util.List;
import com.fundops.fund.entity.FundInfo;
import com.fundops.fund.mapper.FundMapper;
import org.springframework.stereotype.Service;
import com.fundops.common.PageResult;
import com.fundops.common.NotFoundException;

@Service
public class FundService {

    // 缓存 key：基金详情
    private static final String FUND_DETAIL_KEY_PREFIX = "fund:detail:";
    // 缓存互斥锁 key：防止热点 key 失效瞬间大量请求同时打到数据库
    private static final String FUND_DETAIL_LOCK_PREFIX = "fund:lock:detail:";
    // 互斥锁持有时长，需大于一次数据库查询耗时，避免锁提前释放
    private static final Duration LOCK_TTL = Duration.ofSeconds(5);

    private final FundMapper fundMapper;
    private final CacheService cacheService;

    public FundService(FundMapper fundMapper, CacheService cacheService) {
        this.fundMapper = fundMapper;
        this.cacheService = cacheService;
    }

    public List<FundInfo> getAllFunds() {
        return fundMapper.selectAll();
    }

    // 基金详情：Cache Aside 模式，读缓存 -> 未命中查库并回填
    public FundInfo getFundById(Long id) {
        String cacheKey = FUND_DETAIL_KEY_PREFIX + id;

        CacheService.CacheResult cached = cacheService.get(cacheKey);
        if (cached.isHit()) {
            return (FundInfo) cached.value();
        }
        if (cached.isNullHit()) {
            // 空值缓存命中，说明数据库确认不存在，直接返回 404，不再查询数据库
            throw new NotFoundException("基金不存在");
        }

        // 缓存未命中，用互斥锁保证同一时刻只有一个请求去查数据库
        String lockKey = FUND_DETAIL_LOCK_PREFIX + id;
        if (!cacheService.tryLock(lockKey, LOCK_TTL)) {
            // 没抢到锁：说明别的请求正在加载，短暂等待后重试读缓存
            sleepQuietly();
            CacheService.CacheResult retry = cacheService.get(cacheKey);
            if (retry.isHit()) {
                return (FundInfo) retry.value();
            }
            if (retry.isNullHit()) {
                throw new NotFoundException("基金不存在");
            }
            // 仍未命中，直接查库兜底（不再回填，避免多请求重复写）
            return loadFromDb(id, null);
        }

        try {
            // 双重检查：拿到锁之前可能已有别的请求回填了缓存
            CacheService.CacheResult again = cacheService.get(cacheKey);
            if (again.isHit()) {
                return (FundInfo) again.value();
            }
            if (again.isNullHit()) {
                throw new NotFoundException("基金不存在");
            }
            return loadFromDb(id, cacheKey);
        } finally {
            cacheService.unlock(lockKey);
        }
    }

    // 查询数据库并回填缓存；cacheKey 为 null 表示不写缓存
    private FundInfo loadFromDb(Long id, String cacheKey) {
        FundInfo fund = fundMapper.selectById(id);

        if (fund == null) {
            if (cacheKey != null) {
                // 缓存空值，防止缓存穿透
                cacheService.putNull(cacheKey);
            }
            throw new NotFoundException("基金不存在");
        }

        if (cacheKey != null) {
            cacheService.put(cacheKey, fund);
        }
        return fund;
    }

    private void sleepQuietly() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public List<FundInfo> getFundsByType(String fundType)
    {
        return fundMapper.selectByType(fundType);
    }

    /*
    public List<FundInfo> getFundsByPage(int page, int size) {
        int offset = (page - 1) * size;
        return fundMapper.selectPage(offset, size);
    }
    */

    public PageResult<FundInfo> getFundsByPage(int page, int size) {
        int offset = (page - 1) * size;
        List<FundInfo> records = fundMapper.selectPage(offset, size);
        long total = fundMapper.countAll();
        int totalPages = (int) ((total + size - 1) / size);

        // 封装分页结果
        return new PageResult<>(
                page,
                size,
                total,
                totalPages,
                records
        );
    }

    public long countAllFunds() {
        return fundMapper.countAll();
    }
}
