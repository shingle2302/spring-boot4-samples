package com.example.sb4.cas.client.config;

import org.apereo.cas.client.proxy.Cas20ProxyRetriever;
import org.apereo.cas.client.proxy.ProxyGrantingTicketStorage;
import org.apereo.cas.client.proxy.ProxyGrantingTicketStorageImpl;
import org.apereo.cas.client.session.SingleSignOutFilter;
import org.apereo.cas.client.session.SingleSignOutHttpSessionListener;
import org.apereo.cas.client.validation.Cas30ProxyTicketValidator;
import org.apereo.cas.client.validation.Cas30ServiceTicketValidator;
import org.apereo.cas.client.validation.ProxyList;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.cas.ServiceProperties;
import org.springframework.security.cas.authentication.CasAuthenticationProvider;
import org.springframework.security.cas.authentication.NullStatelessTicketCache;
import org.springframework.security.cas.web.CasAuthenticationEntryPoint;
import org.springframework.security.cas.web.CasAuthenticationFilter;
import org.springframework.security.cas.web.authentication.ServiceAuthenticationDetailsSource;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatchers;

import java.nio.charset.StandardCharsets;

/**
 * 生产实践:CAS 客户端安全装配(无 CAS DSL,Spring Security 7 手写装配两条链):
 *
 * <ol>
 *   <li><b>链 A(浏览器)</b>:{@link CasAuthenticationEntryPoint} 拉起跳 CAS 登录 →
 *       {@link CasAuthenticationFilter} 接收 ST + 代言 PGT 回调(/callback.pgt)→ 建立会话(SLO 状态机)。</li>
 *   <li><b>链 B(服务间)</b>:/proxy-api/** 只认代理票据 PT —— 无会话(stateless),
 *       由另一个 {@link AuthenticationManager}(独立 key + /p3/proxyValidate 校验)验证。</li>
 * </ol>
 *
 * <p>三个关键装配点:
 * <ul>
 *   <li><b>链匹配顺序</b>:Security 7 不再对 SecurityFilterChain 排序,@Order 无效,
 *       交给 FilterChainProxy 的先后就是 Bean 声明顺序 —— 精确路径的链 B 必须先于
 *       兜底 "/**" 的链 A 声明(见下方方法排列)。</li>
 *   <li><b>SLO 过滤器</b>:必须用 {@link FilterRegistrationBean} 以 servlet 容器形态
 *       注册(容器才会调 init(),且排整个安全链之前);CasAuthenticationFilter 只进
 *       Spring Security 链、不暴露为独立 Filter Bean(否则 Boot 会二次注册)。</li>
 *   <li><b>PGT 存储</b>:两链共享同一个 {@link ProxyGrantingTicketStorageImpl}
 *       (链 A 验 ST 时 CAS 回调登记 PGT,页面层申请 PT 读取它)。</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableConfigurationProperties(CasClientProperties.class)
public class CasSecurityConfig {

    /** A/B 两链各自的 provider key:防止另一链伪造对方链的已认证 token(防伪盐)。 */
    private static final String CHAIN_A_KEY = "sb4-cas-demo-A";
    private static final String CHAIN_B_KEY = "sb4-cas-demo-B";

    /** PGT 存储:ST 验证经 pgtUrl 回调得来的 PGT 按 pgtIou 登记于此,PT 流程据此取 PT。 */
    @Bean
    ProxyGrantingTicketStorage proxyGrantingTicketStorage() {
        return new ProxyGrantingTicketStorageImpl();
    }

    /** 链 A 的 CAS 协议参数(service 语义:登录回跳地址;默认 artifact 参数名就是 ticket)。 */
    @Bean
    ServiceProperties serviceProperties(CasClientProperties props) {
        ServiceProperties sp = new ServiceProperties();
        sp.setService(props.serviceUrl());
        sp.setSendRenew(false);
        sp.setAuthenticateAllArtifacts(false); // 浏览器链只在登录回跳处收 ST
        return sp;
    }

    /** 代理链协议参数:声称 PT 的目标 service(取 PT 时必须完全一致的字符串)。 */
    @Bean
    ServiceProperties proxyServiceProperties(CasClientProperties props) {
        ServiceProperties sp = new ServiceProperties();
        sp.setService(props.proxyTargetService());
        sp.setSendRenew(false);
        // 关键:任何请求带 ticket 参数都尝试认证(正是无会话链需要的宽松收票语义)
        sp.setAuthenticateAllArtifacts(true);
        return sp;
    }

    /** CAS 推送登出过滤器:必须在 Spring Security 过滤链之前进入 servlet 容器。 */
    @Bean
    FilterRegistrationBean<SingleSignOutFilter> singleSignOutFilterRegistration() {
        FilterRegistrationBean<SingleSignOutFilter> registration =
                new FilterRegistrationBean<>(new SingleSignOutFilter());
        // security filter chain 的默认 order 是 -100;再往前半个身位
        registration.setOrder(-110);
        registration.addUrlPatterns("/*");
        registration.setName("casSingleSignOutFilter");
        return registration;
    }

    /** SLO 会话登记表清理器:容器销毁会话时同步移除 ticket↔session 映射。 */
    @Bean
    ServletListenerRegistrationBean<SingleSignOutHttpSessionListener> singleSignOutListener() {
        return new ServletListenerRegistrationBean<>(new SingleSignOutHttpSessionListener());
    }

    // ---------------- 链 B 先声明:精确路径 /proxy-api/**,必须先于链 A 的 /** 命中 ----------------

    @Bean
    SecurityFilterChain proxyChain(HttpSecurity http,
                                   CasClientProperties props,
                                   @Qualifier("proxyServiceProperties") ServiceProperties proxySp) throws Exception {
        // PT 校验器:与浏览器链同为 Cas30 家族(走 /p3/proxyValidate);下游不再代理,无需 PGT 回调
        Cas30ProxyTicketValidator validator = new Cas30ProxyTicketValidator(props.serverUrlPrefix());
        // 踩坑(实测 401):PT 校验应答必含 cas:proxies 代理链,最外层即本应用自己的 PGT 回调 URL;
        // cas-client 默认 allowedProxyChains 为空 = 一律拒("No proxy chain matched")→ 本端 401。
        // 生产语义:白名单只信自己这层代理 URL(服务端注册表的 proxyPolicy 已限定 8085,双保险)。
        validator.setAllowedProxyChains(
                new ProxyList(java.util.List.<String[]>of(new String[] { props.pgtCallbackUrl() })));

        CasAuthenticationFilter proxyFilter = new CasAuthenticationFilter();
        proxyFilter.setAuthenticationManager(proxyAuthManager(validator));
        proxyFilter.setServiceProperties(proxySp);
        // 校验时声称的 service 从请求自身推导(去掉 ticket 参数后的完整请求地址);
        // 由 ServiceAuthenticationDetails 交给 provider —— 与我们取 PT 时用的 proxyTargetService 一致
        proxyFilter.setAuthenticationDetailsSource(new ServiceAuthenticationDetailsSource(proxySp));

        http
                .securityMatcher(PathPatternRequestMatcher.pathPattern("/proxy-api/**"))
                .csrf(csrf -> csrf.disable())       // 纯 token 校验型链,维持无状态
                .sessionManagement(s -> s.sessionCreationPolicy(
                        org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.anyRequest().authenticated())
                // 无 PT 且未认证 → 直接写 401(不走 sendError:容器 error dispatch 会被错误页
                // 转发到 /error 再被兜底链拦下,最终输出变成 302)
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(401);
                    res.setContentType("application/json;charset=UTF-8");
                    res.getWriter().write(
                            "{\"error\":\"unauthorized\",\"message\":\"代理票据缺失或无效\"}");
                }))
                .addFilterBefore(proxyFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private AuthenticationManager proxyAuthManager(Cas30ProxyTicketValidator validator) {
        CasAuthenticationProvider provider = new CasAuthenticationProvider();
        provider.setAuthenticationUserDetailsService(new AssertionAttributesUserDetailsService());
        provider.setTicketValidator(validator);
        provider.setKey(CHAIN_B_KEY);
        // stateless 空 PT 缓存:不与用户共享任何票据缓存(可换 SpringCacheBasedTicketCache 做重放缓存)
        provider.setStatelessTicketCache(new NullStatelessTicketCache());
        return new ProviderManager(provider);
    }

    // ---------------- 链 A 兜底:浏览器(ST + PGT 回调 + 会话) ----------------

    @Bean
    SecurityFilterChain browserChain(HttpSecurity http,
                                     CasClientProperties props,
                                     @Qualifier("serviceProperties") ServiceProperties sp,
                                     ProxyGrantingTicketStorage pgtStorage) throws Exception {
        CasAuthenticationEntryPoint entryPoint = new CasAuthenticationEntryPoint();
        entryPoint.setServiceProperties(sp);
        entryPoint.setLoginUrl(props.serverUrlPrefix() + "/login");

        Cas30ServiceTicketValidator validator = new Cas30ServiceTicketValidator(props.serverUrlPrefix());
        validator.setProxyCallbackUrl(props.pgtCallbackUrl()); // CAS 在用户会话创建后动态回调此 URL
        validator.setProxyGrantingTicketStorage(pgtStorage);
        // PT(PGT→PT)的兑换端点在 CAS 协议里是 /proxy(v2 ProxyController,+p3 只有 proxyValidate)。
        // 踩坑:最开始拼 “prefix + /p3”→ /p3/proxy,CAS 8 里该路径无 Controller(404),
        // 且官方 Security 忽略清单只有 /proxy;Cas20ProxyRetriever 会在 prefix 下拼 /proxy
        validator.setProxyRetriever(
                new Cas20ProxyRetriever(props.serverUrlPrefix(), StandardCharsets.UTF_8.name()));

        CasAuthenticationFilter casFilter = new CasAuthenticationFilter();
        casFilter.setAuthenticationManager(browserAuthManager(sp, validator));
        casFilter.setServiceProperties(sp);
        casFilter.setFilterProcessesUrl("/login/cas");  // 与 serviceUrl() 的路径一致
        casFilter.setProxyReceptorUrl("/callback.pgt"); // PGT 回调由本过滤器代言响应(读 pgtIou/pgtId 入 storage)
        casFilter.setProxyGrantingTicketStorage(pgtStorage);

        http
                // 兜底浏览器链:除代理路径外的全部请求(链声明/装配顺序不再决定归属)
                .securityMatcher(RequestMatchers.not(
                        PathPatternRequestMatcher.pathPattern("/proxy-api/**")))
                // REST 用户服务供 CAS REST 认证源以 Basic Auth 调用(无会话/无 Cookie),
                // 不走 CSRF;同时保留服务端自己解析 Basic 头做凭据校验
                .csrf(csrf -> csrf.ignoringRequestMatchers(
                        PathPatternRequestMatcher.pathPattern("/rest-auth/**")))
                .authorizeHttpRequests(a -> a
                        // 错误 dispatch(/error)必须放行,否则任何链内异常都会被兜底链
                        // 用 CAS 登录 302 掩盖(经典生产坑)
                        .requestMatchers(PathPatternRequestMatcher.pathPattern("/error")).permitAll()
                        // REST 认证源演示端点:机器调用,凭据校验在控制器内用 Basic Auth 完成
                        .requestMatchers(PathPatternRequestMatcher.pathPattern("/rest-auth/**")).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint)
                        // 踩坑(实测 Whitelabel 403):浏览器停留的旧页面(应用重启/会话过期/
                        // 前进后退),表单里的 _csrf 与当前会话对不上,POST /logout(及 /pt-call)
                        // 的 CSRF 校验失败走 AccessDeniedHandler → Whitelabel 403,死路。
                        // 自愈:CSRF 类 AccessDenied 重定向回 "/" —— 匿名则入口点送去 CAS 登录,
                        // 已登录则首页重新渲染(新 _csrf),用户重提即可;其它真·越权仍 403。
                        .accessDeniedHandler((req, res, ex) -> res.sendRedirect("/")))
                .logout(l -> l.logoutSuccessUrl(props.serverLogoutUrl()))
                // SLO(容器层)在安全链之前;casFilter 在用户名密码过滤器身位处理登录回跳
                .addFilterBefore(casFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private AuthenticationManager browserAuthManager(ServiceProperties sp, Cas30ServiceTicketValidator validator) {
        CasAuthenticationProvider provider = new CasAuthenticationProvider();
        provider.setAuthenticationUserDetailsService(new AssertionAttributesUserDetailsService());
        provider.setServiceProperties(sp);
        provider.setTicketValidator(validator);
        provider.setKey(CHAIN_A_KEY);
        // 会话型浏览器链不维护票据缓存(默认 null,显式化)
        provider.setStatelessTicketCache(new NullStatelessTicketCache());
        return new ProviderManager(provider);
    }
}
