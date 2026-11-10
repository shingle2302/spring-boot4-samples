package com.example.sb4.jackson;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 新特性④:JSON 默认引擎升级为 Jackson 3(默认 Jackson 2 仍是遗留依赖时的迁移选项)。
 *
 * <p>关键差异:
 * <ul>
 *   <li>包名从 {@code com.fasterxml.jackson.**} 全部迁移为 {@code tools.jackson.**}</li>
 *   <li>{@code ObjectMapper} 让位给不可变的 {@code JsonMapper}(builder 构建,线程安全冻结)</li>
 *   <li>Boot 4 默认的 HTTP 消息转换器已切换到 Jackson 3:record 构造器反序列化、
 *       java.time 默认输出 ISO-8601(Boot 3 时代手写 mapper 输出的是时间戳)</li>
 * </ul>
 *
 * <p>验证:
 * <pre>
 * curl http://localhost:8080/jackson/order          # 默认转换器:ISO-8601 日期
 * curl http://localhost:8080/jackson/order-pretty   # 程序化使用不可变 JsonMapper
 * curl -X POST http://localhost:8080/jackson/order -H 'Content-Type: application/json' \
 *      -d '{"orderId":"B-2026-001","amount":199.50,"paidAt":"2026-10-30T10:15:30Z"}'
 * </pre>
 */
@RestController
public class Jackson3Controller {

    /**
     * Jackson 3 风格:builder + 不可变 JsonMapper(替代 Jackson 2 的 new ObjectMapper())。
     */
    private final JsonMapper prettyMapper = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    /**
     * 直接返回 record,由 Boot 4 内置的 Jackson 3 HttpMessageConverter 序列化,
     * Instant 输出 ISO-8601(与 Boot 3 的毫秒时间戳不同)。
     */
    @GetMapping("/jackson/order")
    public OrderEvent order() {
        return new OrderEvent("B-2026-001", new BigDecimal("199.50"), Instant.parse("2026-10-30T10:15:30Z"));
    }

    /** 程序化使用 Spring Boot 4 自动配置的 Jackson 3 JsonMapper(注意返回的是 String)。 */
    @GetMapping("/jackson/order-pretty")
    public String orderPretty() {
        return prettyMapper.writeValueAsString(Map.of(
                "orderId", "B-2026-002",
                "paidAt", Instant.now(),
                "format", "Jackson 3 / tools.jackson.databind.json.JsonMapper"));
    }

    /** 请求体绑定同样走 Jackson 3:record 构造器原生反序列化,无需任何注解。 */
    @PostMapping("/jackson/order")
    public OrderEvent createOrder(@RequestBody OrderEvent order) {
        return order;
    }

    record OrderEvent(String orderId, BigDecimal amount, Instant paidAt) {
    }
}
