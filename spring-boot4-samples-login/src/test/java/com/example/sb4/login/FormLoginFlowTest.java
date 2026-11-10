package com.example.sb4.login;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.client.RestTestClient;

import org.springframework.util.MultiValueMap;
import org.springframework.http.ResponseCookie;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产实践:NoSSO(本地表单登录)全流程回归(RANDOM_PORT 走真实过滤器链)。
 *
 * <ul>
 *   <li>默认登录页同时提供两种入口:本地表单 + SSO(/oauth2/authorization/demo-web)</li>
 *   <li>表单带 CSRF token 完整登录,会话建立后首页显示身份与"本地表单"标记</li>
 * </ul>
 *
 * SSO 授权码跳转的完整链路需要授权服务器(9000)在场,见模块 README 的双应用联调;
 * 客户端注册 wiring 见 {@link OidcClientWiringTest}。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.security.oauth2.client.registration.demo-web.client-id=demo-web",
                "spring.security.oauth2.client.registration.demo-web.client-name=demo",
                "spring.security.oauth2.client.registration.demo-web.client-authentication-method=none",
                "spring.security.oauth2.client.registration.demo-web.authorization-grant-type=authorization_code",
                "spring.security.oauth2.client.registration.demo-web.scope=openid,profile",
                "spring.security.oauth2.client.registration.demo-web.provider=local-as"})
@AutoConfigureRestTestClient
class FormLoginFlowTest {

    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"");

    @Autowired
    private RestTestClient rest;

    @Test
    void unauthenticatedRequestRedirectsToLowercaseLoginPage() {
        var result = rest.get().uri("/")
                .exchange()
                .expectStatus().is3xxRedirection()
                .expectBody(String.class)
                .returnResult();
        // 未登录访问受保护页面 → 重定向到 /login(默认页同时给两种登录方式)
        assertTrue(result.getResponseHeaders().getLocation().toString().contains("/login"));
    }

    @Test
    void defaultLoginPageShowsOAuthProviderLink() {
        var page = rest.get().uri("/login")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();
        assertNotNull(page);
        assertTrue(page.contains("/oauth2/authorization/demo-web"),
                "默认页应包含 SSO 入口:" + page);
    }

    @Test
    void formLoginEndsWithAuthenticatedHomePage() {
        // 1) 登录页取 CSRF token 与会话 cookie
        var response = rest.get().uri("/login")
                .exchange()
                .expectStatus().isOk();
        var result = response.expectBody(String.class).returnResult();
        Matcher csrf = CSRF.matcher(new String(result.getResponseBodyContent(), java.nio.charset.StandardCharsets.UTF_8));
        assertTrue(csrf.find(), "默认登录页应含 _csrf 隐藏域");
        String cookie = cookieHeader(result.getResponseCookies());

        // 2) 提交表单(NoSSO 路线)
        var after = rest.post().uri("/login")
                .contentType(org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED)
                .headers(h -> h.set("Cookie", cookie))
                .body("username=admin&password=Sb4Demo!2028&_csrf=" + csrf.group(1))
                .exchange()
                .expectStatus().is3xxRedirection()
                .expectBody(String.class)
                .returnResult();
        String sessionCookie = cookieHeader(after.getResponseCookies());
        assertNotNull(sessionCookie.split("=").length > 1 ? sessionCookie : null, "登录后应有会话 cookie");
        String redirectedTo = String.valueOf(after.getResponseHeaders().getLocation());
        assertTrue(redirectedTo.endsWith("/") && !redirectedTo.contains("error"),
                "登录成功跳回首页,实际跳转=" + redirectedTo);

        // 3) 带会话访问首页:身份为本地账号 admin,且标记为"非 SSO"
        var home = rest.get().uri("/")
                .headers(h -> h.set("Cookie", sessionCookie))
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();
        assertNotNull(home);
        assertTrue(home.contains("admin"), "首页应显示本地账号名:" + home);
        assertTrue(home.contains("本地表单(NoSSO)"), "首页应标注 NoSSO 登录形态:" + home);
    }

    private static String cookieHeader(MultiValueMap<String, ResponseCookie> cookies) {
        // MultiValueMap extends Map<K, List<V>>:values 得先展平
        return cookies.values().stream()
                .flatMap(java.util.List::stream)
                .map(c -> c.getName() + "=" + c.getValue())
                .reduce((a, b) -> a + "; " + b)
                .orElse("");
    }
}
