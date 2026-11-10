package com.example.sb4.it;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 二期:授权码(PKCE)SSO 全链路 —— 此前 login 模块的测试用"显式端点、不起授权服务器"
 * 只验证了客户端 wiring;这里真起 oauth2-server(9000) + login(8081),
 * 用客户端替身跟着 HTTP 重定向走完全部六跳:
 *
 * <ol>
 *   <li>login 应用 /oauth2/authorization/demo-web → 302 去授权服务器</li>
 *   <li>/oauth2/authorize 未登录 → 302 到授权服务器自己的 /login</li>
 *   <li>授权服务器登录页:取 CSRF + 会话</li>
 *   <li>提交 ituser 表单 → SavedRequest 续跳 authorize → 发码 302 回 login 应用回调</li>
 *   <li>回调端点用码换 token(客户端 PKCE 校验),建立 8081 会话</li>
 *   <li>访问首页:身份为 SSO claims 的 ituser,并标注 SSO 登录方式</li>
 * </ol>
 */
class SsoAuthorizationCodeFlowIntegrationTest {

    private static final String LOGIN_APP = "http://localhost:8081";
    private static final String AUTH_SERVER = "http://localhost:9000";

    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"");

    private static ConfigurableApplicationContext authServer;
    private static ConfigurableApplicationContext loginApp;

    private final ItHttp browser = new ItHttp();

    @BeforeAll
    static void startApps() {
        authServer = EmbeddedApps.authorizationServer();
        loginApp = EmbeddedApps.loginServer(); // issuer 元数据此时必然可达(9000 已起)
    }

    @AfterAll
    static void stopApps() {
        if (loginApp != null) {
            loginApp.close();
        }
        if (authServer != null) {
            authServer.close();
        }
    }

    @Test
    void authorizationServerPublishesDiscoveryDocument() throws Exception {
        var resp = browser.get(AUTH_SERVER + "/.well-known/openid-configuration");
        assertEquals(200, resp.status());
        assertTrue(resp.body().contains("\"authorization_endpoint\""),
                "OIDC 发现文档应包含 authorization_endpoint:" + resp.body());
        assertTrue(resp.body().contains(AUTH_SERVER + "/oauth2/authorize"),
                "端点应指向固定 9000:" + resp.body());
    }

    @Test
    void ssoAuthorizationCodeFlowEndsWithSsoMarkedHomePage() throws Exception {
        // (1) login 应用 SSO 入口:302 指向授权服务器 authorize,同时种下 8081 会话
        var resp = browser.get(LOGIN_APP + "/oauth2/authorization/demo-web");
        assertEquals(302, resp.status(), "SSO 入口应重定向");
        assertTrue(resp.location().startsWith(AUTH_SERVER + "/oauth2/authorize"),
                "应跳去授权服务器,实际: " + resp.location());
        // 记录原始 authorize 请求(同一 state/PKCE):登录后可能需要重放(见第 4 步)
        String originalAuthorizeUrl = resp.location();

        // (2) authorize 端点未登录 → 302 到授权服务器自己的 /login(相对 Location 已绝对化)
        resp = browser.get(resp.location());
        assertEquals(302, resp.status(), "改跳授权服务器登录页,实际: " + resp.location());
        assertTrue(resp.location().startsWith(AUTH_SERVER + "/login"), "实际: " + resp.location());
        resp = browser.get(resp.location());
        assertEquals(200, resp.status(), "登录页应可匿名访问");

        // (3) 登录页取 CSRF + 授权服务器会话
        Matcher csrf = CSRF.matcher(resp.body());
        assertTrue(csrf.find(), "登录页应含 _csrf 隐藏域:\n" + resp.body());
        String form = "username=ituser&password=Sb4Demo!2028&_csrf="
                + URLEncoder.encode(csrf.group(1), StandardCharsets.UTF_8);

        // (4) 提交表单登录。SAS 默认链的成功跳转是 "/",重定向链只会把 SavedRequest
        //     带回 authorize 作为授权码;如果它只是应用根路径,直接重放原始 authorize
        resp = browser.postForm(AUTH_SERVER + "/login", form);
        assertEquals(302, resp.status(), "表单登录应成功跳转");
        if (resp.location() != null && resp.location().equals(AUTH_SERVER + "/")) {
            resp = browser.get(originalAuthorizeUrl);
        }
        for (int hop = 0; hop < 5
                && resp.status() == 302
                && !resp.location().startsWith(LOGIN_APP); hop++) {
            resp = browser.get(resp.location()); // 续跳 authorize → 发码
        }
        assertEquals(302, resp.status(), "应停在发码重定向,实际: " + resp.location());
        assertTrue(resp.location().startsWith(LOGIN_APP + "/login/oauth2/code/demo-web"),
                "重定向应带回登录应用的回调端点(带 code/state),实际: " + resp.location());
        assertEquals(302, resp.status(), "应停在发码重定向,实际: " + resp.location());
        assertTrue(resp.location().startsWith(LOGIN_APP + "/login/oauth2/code/demo-web"),
                "重定向应带回登录应用的回调端点(带 code/state),实际: " + resp.location());

        // (5) login 应用回调,携初始 8081 会话换到 token,网站登录态建立
        resp = browser.get(resp.location());
        assertEquals(302, resp.status(), "换码成功应跳首页,实际: " + resp.location());

        // (6) 首页:身份为 SSO claims 的 ituser + SSO 标注
        resp = browser.get(resp.location());
        assertEquals(200, resp.status());
        assertTrue(resp.body().contains("SSO(OIDC 授权码)"),
                "首页应标注 SSO 登录方式:\n" + resp.body());
        assertTrue(resp.body().contains("ituser"),
                "首页身份应为授权服务器账号(sub claim):\n" + resp.body());
    }
}
