package com.example.sb4.resilience;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.stereotype.Service;

/**
 * 框架级并发限流:方法级别限流,不需要 Resilience4j 也能做到(BLOCK 会排队等待)。
 */
@Service
public class WarehouseService {

    private final AtomicInteger concurrent = new AtomicInteger();
    private final AtomicInteger maxObserved = new AtomicInteger();

    /**
     * 同一时刻最多 2 个方法体在线执行,其余 BLOCK 排队等待;
     * 也可以用 ConcurrencyLimit.ThrottlePolicy.REJECT 直接拒绝。
     */
    @ConcurrencyLimit(2)
    public String prepare(String orderLine, long workMillis) {
        int current = concurrent.incrementAndGet();
        maxObserved.accumulateAndGet(current, Math::max);
        try {
            Thread.sleep(workMillis);
            return orderLine + " 备货完成";
        }
        catch (InterruptedException willRestore) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("被打断");
        }
        finally {
            concurrent.decrementAndGet();
        }
    }

    public int currentMaxObserved() {
        return maxObserved.get();
    }
}
