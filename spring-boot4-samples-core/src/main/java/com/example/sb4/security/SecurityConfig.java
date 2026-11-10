package com.example.sb4.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import static org.springframework.security.config.Customizer.withDefaults;

/**
 * 生产实践⑱:安全基线(Spring Security 7 / Boot 4 spring-boot-security 模块)。
 *
 * <p>Boot 3 → 4:安全自动配置同样模块化(boot jar 里拆出 spring-boot-security),
 * 但声明方式不变 —— 一条 SecurityFilterChain + 方法级 @PreAuthorize。
 * 这里按"API 服务"的生产惯例配置:
 *
 * <ul>
 *   <li><b>默认拒绝</b>:未显式放行的路径一律 denyAll(宁缺勿滥)</li>
 *   <li><b>无状态</b> + 关闭 CSRF:REST API 用令牌/Basic 鉴权,
 *       不落服务端会话(CSRF 只对 cookie 会话才有意义)</li>
 *   <li><b>Actuator 分层</b>:health 匿名可探测(K8s liveness/readiness),
 *       其余管理端点要 ADMIN 角色,配合 `show-details: when-authorized`</li>
 *   <li><b>H2 控制台</b>放行 + frameOptions sameOrigin(否则页面白屏),
 *       生产环境应当整个禁用/移除</li>
 *   <li><b>演示身份</b>:application.yml 的 spring.security.user.*(密码走环境变量
 *       {@code SB4_ADMIN_PASSWORD});生产改接 IdP/JWT/OAuth2 Resource Server</li>
 * </ul>
 *
 * <p>K8s 探针习惯:GET /actuator/health 无需认证,Docker/dev tools 直接可用。
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // API 风格:无状态,不做服务端会话;非浏览器客户端无需 CSRF 防护
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth
                        // 入口页与错误页匿名可看
                        .requestMatchers("/", "/error").permitAll()
                        // liveness/readiness 探针匿名(K8s/Docker healthcheck 需要)
                        .requestMatchers("/actuator/health/**").permitAll()
                        // 其余管理端点收进 ADMIN 角色(见 ObservabilityEndpointsTest)
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        // ⑱ 演示的受保护 API
                        .requestMatchers("/security/**").hasRole("ADMIN")
                        // 各演示端点:生产中按业务域逐个收敛
                        .requestMatchers("/api/**", "/beans", "/headers/**", "/httpclient/**",
                                "/h2-console/**", "/jackson/**", "/jms/**", "/nullsafety/**",
                                "/resilience/**", "/unmarked/**", "/validation/**",
                                "/cache/**", "/vthreads/**", "/graphql", "/graphiql").permitAll()
                        .anyRequest().denyAll())

                // HTTP Basic:适合 curl/脚本演示;生产用 JWT/OAuth2 Resource Server
                .httpBasic(withDefaults())

                .headers(h -> h
                        // H2 Console 内嵌 <iframe/frameset>,必须 sameOrigin 才能渲染
                        .frameOptions(frame -> frame.sameOrigin()));

        return http.build();
    }
}
