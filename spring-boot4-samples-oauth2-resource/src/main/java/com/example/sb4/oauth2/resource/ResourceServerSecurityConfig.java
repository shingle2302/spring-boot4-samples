package com.example.sb4.oauth2.resource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import static org.springframework.security.config.Customizer.withDefaults;

/**
 * 生产实践:资源服务器过滤器链(Bearer Token / JWT)。
 *
 * <p>与 SSO(formLogin/oauth2Login)的区别:这里没有任何登录动作与重定向 ——
 * 不是合法 JWT 就直接 401/403,典型 API 服务形态。
 *
 * <p>JWT 校验器由 Boot 按属性自动装配(issuer-uri 或 public-key-location,
 * 两者同时存在时 Boot 会分别条件装配,不产生歧义);scope → 权限映射默认是
 * {@code scope} claim Campe {@code SCOPE_xxx}。
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class ResourceServerSecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth
                        // 服务间调用的触发端点:演示走授权服务器拿 token 调回自己
                        .requestMatchers("/api/self", "/api/self/**").permitAll()
                        // 细粒度授权:写操作要 api.write scope(读 token 调});
                        .requestMatchers(HttpMethod.POST, "/api/products/**").hasAuthority("SCOPE_api.write")
                        // 其余 API 需要合法 JWT(读接口只验证"验签通过")
                        .anyRequest().authenticated())

                // Bearer Token 校验:JwtDecoder 来自 Boot 自產配置(issuer/jwk/public-key 三选)
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(withDefaults()));

        return http.build();
    }
}
