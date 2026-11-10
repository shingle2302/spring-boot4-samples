package com.example.sb4.cas.client;

import com.example.sb4.cas.client.config.AssertionAttributesUserDetailsService;
import org.apereo.cas.client.authentication.AttributePrincipalImpl;
import org.apereo.cas.client.proxy.ProxyGrantingTicketStorage;
import org.apereo.cas.client.validation.AssertionImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.security.cas.ServiceProperties;
import org.springframework.security.cas.authentication.CasAssertionAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产实践:CAS 客户端 wiring 与属性映射单测(全程离线)。
 *
 * <p>CasAuthenticationFilter 等过滤器是安全链装配方法里的局部对象(故意不做成 Bean,
 * 避免 Boot 二次注册),因此这里验证"静态形态":两条链各自的 {@link ServiceProperties}
 * 协议参数、PGT 存储、SLO 容器层过滤器注册,以及断言属性 → 用户详情的映射规则。
 * 真链路(ST 验证/属性释放/SLO/PT)见 it 模块与模块 README 联调章节。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = "spring.main.web-application-type=servlet")
class CasClientWiringTest {

    private static final AssertionAttributesUserDetailsService USER_DETAILS =
            new AssertionAttributesUserDetailsService();

    @Autowired
    private ApplicationContext context;

    @Test
    void twoChainsExposeDistinctServicePropertiesAndSharedPgtStorage() {
        // 两条链(A 浏览器/B 代理)各自有协议参数 Bean,service 指向不同地址
        Map<String, ServiceProperties> sps = context.getBeansOfType(ServiceProperties.class);
        assertEquals(2, sps.size(), "应存在链 A/链 B 两份 ServiceProperties:" + sps.keySet());
        var services = sps.values().stream().map(ServiceProperties::getService).distinct().toList();
        assertEquals(2, services.size(), "两条链的 service 不应相同");

        // A 链只在登录回跳收票;B 链任意工单都收(无会话语义)
        var allArtifacts = sps.values().stream()
                .map(ServiceProperties::isAuthenticateAllArtifacts).toList();
        assertTrue(allArtifacts.contains(Boolean.FALSE) && allArtifacts.contains(Boolean.TRUE),
                "链 A 应为 false(仅登录回跳)、链 B 应为 true(任意工单):" + allArtifacts);

        // PGT 存储全局共享(A 链收 PGT、PT 申请读取同一份)
        ProxyGrantingTicketStorage storage = context.getBean(ProxyGrantingTicketStorage.class);
        String iou = "PGTIOU-test-" + UUID.randomUUID();
        storage.save(iou, "PGT-test");
        assertEquals("PGT-test", storage.retrieve(iou));
    }

    @Test
    @SuppressWarnings("unchecked")
    void sloFilterRegisteredAtContainerLayerBeforeSecurityChain() {
        // SLO 过滤器必须以 servlet 容器形态注册(容器才调 init(),且排在安全链之前)
        Map<String, FilterRegistrationBean<?>> registrations =
                (Map<String, FilterRegistrationBean<?>>) (Map<?, ?>)
                        context.getBeansOfType((Class<?>) FilterRegistrationBean.class);
        assertTrue(registrations.values().stream()
                        .anyMatch(r -> r.getFilter() instanceof
                                org.apereo.cas.client.session.SingleSignOutFilter),
                "SingleSignOutFilter 应注册为容器层 Filter:" + registrations.keySet()
                        + "(bean 数 " + registrations.size() + ")");
        assertTrue(context.getBeansOfType(ServletListenerRegistrationBean.class).values().stream()
                        .anyMatch(l -> l.getListener() instanceof
                                org.apereo.cas.client.session.SingleSignOutHttpSessionListener),
                "SingleSignOutHttpSessionListener 应注册为容器层监听器");
    }

    @Test
    void assertionAttributesMapToUserDetailsWithExtraRoles() {
        var principal = new AttributePrincipalImpl("casdemo",
                Map.of("displayName", "样例用户", "roles", "ROLE_DEMO"));
        var assertion = new AssertionImpl(principal);
        var token = new CasAssertionAuthenticationToken(assertion, "ST-xx");

        UserDetails user = USER_DETAILS.loadUserDetails(token);

        assertEquals("casdemo", user.getUsername());
        assertTrue(user.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_USER")));
        assertTrue(user.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_DEMO")),
                "断言属性 roles 应映射为附加角色");
        assertFalse(user.getAuthorities().isEmpty());
    }

    @Test
    void assertionPrincipalUsedVerbatimAsUsername() {
        // 空属性断言:直接取 principal 名作用户名(演示库补发 display_name 等由首页展示,不参与授权)
        var principal = new AttributePrincipalImpl(UUID.randomUUID().toString());
        var assertion = new AssertionImpl(principal);
        var token = new CasAssertionAuthenticationToken(assertion, "ST-yy");
        String username = USER_DETAILS.loadUserDetails(token).getUsername();
        assertEquals(principal.getName(), username);
    }
}
