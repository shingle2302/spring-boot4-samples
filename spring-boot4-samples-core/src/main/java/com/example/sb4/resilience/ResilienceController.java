package com.example.sb4.resilience;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 韧性示例入口。
 *
 * <p>验证重置:
 * <pre>
 * curl 'http://localhost:8080/resilience/charge?orderId=510'      # 触发重试,观察失败→重试经过的时延
 * curl http://localhost:8080/resilience/charge-stats
 *
 * # 并行 5 个请求,观察限流(同刻最多 2 个方法执行,BLOCK 排队):
 * for i in 1 2 3 4 5; do curl -s "http://localhost:8080/resilience/work/$i?workMillis=500" & done
 * curl http://localhost:8080/resilience/limit-stats   # maxObserved ≤ 2
 * wait
 * </pre>
 */
@RestController
public class ResilienceController {

    private final PaymentService paymentService;

    private final WarehouseService warehouseService;

    public ResilienceController(PaymentService paymentService, WarehouseService warehouseService) {
        this.paymentService = paymentService;
        this.warehouseService = warehouseService;
    }

    @GetMapping("/resilience/charge")
    public Map<String, Object> charge(@RequestParam(defaultValue = "510") String orderId) {
        long start = System.currentTimeMillis();
        PaymentService.ChargeResult result;
        try {
            result = paymentService.charge(orderId);
        }
        catch (Exception ex) {
            return Map.of(
                    "result", "最终失败: " + ex.getMessage(),
                    "costMillis", System.currentTimeMillis() - start,
                    "tip", "再次调用同一 orderId 会重新走一遍失败→重试流程");
        }
        return Map.of(
                "attemptCount", result.attempts(),
                "result", result.message(),
                "costMillis", System.currentTimeMillis() - start);
    }

    @GetMapping("/resilience/work/{line}")
    public Map<String, Object> work(@PathVariable String line,
            @RequestParam(defaultValue = "300") long workMillis) {
        return Map.of("result", warehouseService.prepare(line, workMillis),
                "note", "同刻最多 2 个 prepare 在执行,其余 BLOCK 排队");
    }

    @GetMapping("/resilience/limit-stats")
    public Map<String, Object> limitStats() {
        return Map.of("maxConcurrentObserved", warehouseService.currentMaxObserved());
    }
}
