package com.example.sb4.cas.client;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产实践:CAS 客户端离线回归(不需要真实 CAS 在场,走 RANDOM_PORT 真实过滤器链):
 *
 * <ol>
 *   <li>链 A:匿名访问受保护首页 → 302 到 CAS 登录页,service= 即本应用的登录回跳地址</li>
 *   <li>链 B:/proxy-api/echo 未带 PT → 401(无浏览器跳转语义,服务间形态)</li>
 *   <li>PT 演示入口 /pt-call 匿名不可达(POST 被 CSRF 拦,由 accessDeniedHandler 自愈重定向回首页)</li>
 * </ol>
 *
 * ST 验证、属性释放、SLO 推送与 PT 全链路需要真实 CAS(8084),见 it 模块
 * {@code CasFullFlowIntegrationTest}(端口探测条件启用)与模块 README 联调章节。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class CasClientSecurityFlowTest {

    private static final String CAS_LOGIN_URL = "https://localhost:8084/cas/login";
    private static final String ENCODED_SERVICE =
            "service=http%3A%2F%2Flocalhost%3A8085%2Flogin%2Fcas";

    @Autowired
    private RestTestClient rest;

    @Test
    void anonymousHomePageRedirectsToCasEntryPoint() {
        var result = rest.get().uri("/")
                .exchange()
                .expectStatus().is3xxRedirection()
                .expectBody(String.class)
                .returnResult();
        URI location = result.getResponseHeaders().getLocation();
        assertNotNull(location, "应重定向到 CAS 登录入口");
        // Security 的 CasAuthenticationEntryPoint 会把 service 参数整体 URL 编码后拼到登录页后
        assertEquals(URI.create(CAS_LOGIN_URL), URI.create(
                location.getScheme() + "://" + location.getAuthority() + location.getPath()),
                "重定向目标应为 CAS 登录页");
        assertEquals(ENCODED_SERVICE, location.getRawQuery(),
                "service 必须是本应用注册的回跳地址(URL 编码后):" + location.getRawQuery());

        // 重定向响应同时应建立本地会话(SSO 回跳时同一会话要接收 ST)
        var cookies = result.getResponseHeaders().get(HttpHeaders.SET_COOKIE);
        assertTrue(cookies != null && cookies.stream().anyMatch(c -> c.contains("JSESSIONID")),
                "入口点应种下本地会话(供回跳复用):" + cookies);
    }

    @Test
    void proxyEndpointRejectsMissingProxyTicket() {
        rest.get().uri("/proxy-api/echo")
                .exchange()
                .expectStatus().isEqualTo(401);
    }

    @Test
    void ptCallDemoAlsoRequiresSsoSession() {
        // 匿名 POST 撞上 CSRF 校验(无令牌);CasSecurityConfig 的 accessDeniedHandler
        // 把 CSRF 失败自愈重定向回 "/"(匿名用户随后被 CAS 入口点送去登录),仍属"未登录不可达"
        rest.post().uri("/pt-call")
                .exchange()
                .expectStatus().is3xxRedirection();
    }
}
