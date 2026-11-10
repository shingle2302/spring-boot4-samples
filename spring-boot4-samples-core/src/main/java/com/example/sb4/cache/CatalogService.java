package com.example.sb4.cache;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 生产实践㉑:本地缓存(Caffeine)效果演示的服务层。
 *
 * <p>{@code @Cacheable} 把方法返回值放进名为 "products" 的缓存;
 * 命中时直接返回缓存值,方法体(慢调用)不再执行 —— 由命中计数可见。
 *
 * <p>真实业务里"慢调用"通常是一次远程调用或昂贵计算;缓存在 application.yml 里
 * 显式配置容量上限与过期时间(spring.cache.caffeine.spec)—— 本地缓存的
 * 两条铁律:不放任无限增长、不让数据陈旧到出事故。
 */
@Service
public class CatalogService {

    /** 真实方法被执行的次数(命中缓存时不增加)。 */
    private final AtomicInteger backingStoreInvocations = new AtomicInteger();
    private final AtomicLong backingStoreMillis = new AtomicLong();

    @Cacheable(cacheNames = "products")
    public String findById(String sku) {
        // 模拟一次 ~150ms 的昂贵查询(RPC/DB)
        long start = System.nanoTime();
        try {
            Thread.sleep(150);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        backingStoreMillis.addAndGet((System.nanoTime() - start) / 1_000_000);
        backingStoreInvocations.incrementAndGet();
        return "product-" + sku;
    }

    public int backingStoreInvocations() {
        return backingStoreInvocations.get();
    }

    public long backingStoreMillis() {
        return backingStoreMillis.get();
    }
}
