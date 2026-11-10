package com.example.sb4.resilience;

import java.util.concurrent.TimeUnit;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/**
 * 新特性⑤:由 Spring Framework 7(随 Boot 4 引入)提供的核心韧性能力。
 * {@code @EnableResilientMethods} 开启后,
 * 管理代理 Bean 上的 {@code @Retryable}/@ConcurrencyLimit 注解即会生效。
 */
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
public class ResilienceConfig {
}
