package com.example.sb4.cas.server;

import org.apereo.cas.web.CasWebSecurityConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 生产实践:overlay 附加自动配置 —— P3 代理票据授权豁免。
 *
 * <p>CAS 官方对 spring-security-cas 的 PT(代理票据)校验端点提供了两套 HTTP 认证面:
 * v2 的 {@code /p3/proxyValidate} 与 v2 的 {@code /proxy}(PGT 兑换 PT 的端点,由
 * v2 ProxyController 承接)。官方 webapp 的 Security 忽略清单只放行 {@code /proxy};
 * {@code /p3/proxy} 作为"验 PT"通道默认要求强认证,而第三方服务验 PT 时是
 * back-channel、只持 PT 本身 → {@code /p3/proxy} 会被重定向到登录页,验票必 302 失败。
 *
 * <p>解法:通过官方 {@link CasWebSecurityConfigurer} 扩展点把 {@code /p3/proxy} 加进
 * Security 忽略清单(端点本身仍校验 PT 的有效性,豁免的只是"访问者身份"的 HTTP 认证,
 * 这是 CAS 代理链协议题设的一部分,不是安全缺口)。
 *
 * <p>注册方式见 {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports}
 * (CAS war 装配与 classpath 形态通用)。
 */
@Configuration(proxyBeanMethods = false)
public class CasP3ProxyEndpointSecurityAutoConfiguration {

    @Bean
    public CasWebSecurityConfigurer<Void> casP3ProxyEndpointSecurityConfigurer() {
        return new CasWebSecurityConfigurer<>() {
            @Override
            public List<String> getIgnoredEndpoints() {
                return List.of("/p3/proxy");
            }
        };
    }
}
