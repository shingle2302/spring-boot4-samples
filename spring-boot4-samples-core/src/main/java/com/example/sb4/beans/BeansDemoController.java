package com.example.sb4.beans;

import java.time.Clock;
import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 验证:直接注入由 BeanRegistrar 程序化注册的 Clock / Instant。
 *
 * <pre>
 * curl http://localhost:8080/beans   # appStartedAt 是容器启动时间(惰性问题除外)
 * </pre>
 */
@RestController
public class BeansDemoController {

    private final Clock clock;

    private final Instant appStartedAt;

    public BeansDemoController(Clock clock, Instant appStartedAt) {
        this.clock = clock;
        this.appStartedAt = appStartedAt;
    }

    @GetMapping("/beans")
    public Map<String, Object> registeredBeans() {
        return Map.of(
                "feature", "BeanRegistrar 程序化注册",
                "now", clock.instant(),
                "appStartedAt", appStartedAt);
    }
}
