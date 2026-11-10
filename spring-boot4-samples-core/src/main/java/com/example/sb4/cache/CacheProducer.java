package com.example.sb4.cache;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * 生产实践㉑:打开 Spring Cache 抽象。Boot 4 的 CacheAutoConfiguration
 * 只有在出现 @EnableCaching 后才会装配 CacheManager(与 Boot 3 语义一致)。
 * 缓存实现与容量/过期策略统一走 application.yml:
 *
 * <pre>
 * spring.cache.type: caffeine
 * spring.cache.caffeine.spec: maximumSize=200,expireAfterWrite=60s
 * </pre>
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
public class CacheProducer {
}
