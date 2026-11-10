package com.example.sb4.resilience;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;

/**
 * 框架级重试:不再需要 spring-retry 依赖,
 * 直接使用 {@code org.springframework.resilience.annotation.@Retryable}(Spring Framework 7 新增)。
 *
 * <p>注意与 Spring Retry 的旧 @Retryable 区别:参数是 {@code maxRetries},
 * 含义为"重试次数",总调用次数 = maxRetries + 1(旧的 maxAttempts 是总次数,易混淆)。
 */
@Service
public class PaymentService {

    private final Map<String, Integer> callsByOrder = new ConcurrentHashMap<>();

    /**
     * 演示:对 FlakyPaymentException 重试,最多额外重试 3 次,
     * 200ms 起步、1.5 倍退避、上限 1s,总超时 10s。
     * 失败模式:同一个订单的前两次调用必然失败,第三次成功(便于观察重试效果)。
     */
    @Retryable(value = FlakyPaymentException.class,
            maxRetries = 3,
            delay = 200,
            multiplier = 1.5,
            maxDelay = 1000,
            timeout = 10_000)
    public ChargeResult charge(String orderId) {
        int attempts = callsByOrder.compute(orderId, (id, n) -> n == null ? 1 : n + 1);
        if (attempts < 3) {
            throw new FlakyPaymentException("第 " + attempts + " 次调用支付通道失败: " + orderId);
        }
        return new ChargeResult(orderId, attempts, "支付成功");
    }

    /** 清空指定订单的失败模式,便于重复验证。 */
    public void reset(String orderId) {
        callsByOrder.remove(orderId);
    }

    record ChargeResult(String orderId, int attempts, String message) {
    }

    static class FlakyPaymentException extends RuntimeException {
        FlakyPaymentException(String message) {
            super(message);
        }
    }
}
