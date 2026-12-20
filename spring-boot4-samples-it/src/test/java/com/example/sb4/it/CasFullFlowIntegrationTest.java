package com.example.sb4.it;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 三期:CAS 8 真服务端(8084)与 cas-client(8085)的 SSO 联调。
 *
 * <p>分层要求:日常 reactor {@code ./mvnw test} 不允许起真实 CAS —— 本测试类用
 * {@link EnabledIf @EnabledIf} 探测 8084 TCP/HTTP:不在场整体跳过;在场(如手工
 * {@code java -jar} 起了 cas-server)才跑真链路。8085 客户端由 {@link EmbeddedApps}
 * 内嵌拉起,端口必须保持 8085(service 回调地址与 CAS 服务注册表逐字符契约)。
 *
 * <p>浏览器替身跟随真实重定向走完全链路:
 * <ol>
 *   <li>匿名访问 8085 首页 → 302 到 CAS 登录页(8084/cas/login,service=登录回跳地址)</li>
 *   <li>提交演示账号表单(execution webflow 状态 + 隐藏域整体回传)→ 302 带回 ST</li>
 *   <li>8085 /login/cas 验证 ST(CAS 服务器回调 /callback.pgt 登记 PGT)→ 建立会话</li>
 *   <li>首页展示断言属性(属性释放:displayName / email 等)</li>
 *   <li>PT 演示:POST /pt-call 以 PGT 申请 PT 并出站调 /proxy-api/echo(链 B)</li>
 *   <li>登出:CAS /logout 推送 SLO,8085 会话被后台登出请求摧毁</li>
 * </ol>
 */
@EnabledIf(value = "casServerAlive", disabledReason = "真实 CAS(8084)未在场:跳过联调(日常回归不依赖 CAS)")
class CasFullFlowIntegrationTest {

    private static final String CAS = "https://localhost:8084/cas";
    private static final String CLIENT = "http://localhost:8085";
    private static final String LOGIN_USER = "casdemo";
    private static final String LOGIN_PASSWORD = "Sb4Demo!2028";

    private static ConfigurableApplicationContext clientApp;

    private final ItHttp browser = new ItHttp();

    /** 类级条件:8084 TCP 存活且 /cas/login 可访问(探一次,不做缓存,TCP 检查即可)。 */
    @SuppressWarnings("unused") // 由 @EnabledIf 按名引用
    static boolean casServerAlive() {
        try (Socket socket = new Socket()) {
            socket.connect(new java.net.InetSocketAddress(InetAddress.getLoopbackAddress(), 8084), 500);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @BeforeAll
    static void startClient() {
        clientApp = EmbeddedApps.casClient();
    }

    @AfterAll
    static void stopClient() {
        if (clientApp != null) {
            clientApp.close();
        }
    }

    @Test
    void fullSsoFlowWithAttributeReleaseProxyTicketAndSlo() throws Exception {
        // 0) 服务器根路径应重定向到 CAS 登录页(8084 根路径不在 /cas 上下文内,由 Tomcat Valve 拦截)
        ItHttp.Resp root = browser.get("https://localhost:8084/");
        assertEquals(302, root.status(), "根路径应重定向到登录页:" + root.status());
        assertNotNull(root.location(), "根路径重定向应带 Location");
        assertTrue(root.location().endsWith("/cas/login"), "根路径应跳到 /cas/login:" + root.location());

        // 1) 匿名首页 → CAS 登录页
        ItHttp.Resp entry = browser.get(CLIENT + "/");
        assertEquals(302, entry.status(), "匿名访问应被入口点重定向");
        assertNotNull(entry.location());
        assertTrue(entry.location().startsWith(CAS + "/login"), "应重定向到 CAS 登录:" + entry.location());
        assertTrue(entry.location().contains("service="), "回跳 service 必须携带:" + entry.location());

        // 2) 登录页:收集全部隐藏域(execution 等)与 CSRF
        ItHttp.Resp loginPage = browser.get(entry.location());
        assertEquals(200, loginPage.status(), "CAS 登录页应可达");
        assertTrue(loginPage.body().contains("name=\"username\""), "应是 CAS 登录表单页:" + loginPage.status());
        Form form = parseForm(loginPage.body(), CAS + "/login", entry.location());

        // 3) 提交演示账号(仅复用登录页的隐藏域,避免误抓不含 value 的声明)
        ItHttp.Resp afterLogin = browser.postForm(form.action, form.post(LOGIN_USER, LOGIN_PASSWORD));
        assertNotNull(afterLogin.location(), "登录成功应回跳 service");
        assertTrue(afterLogin.location().startsWith(CLIENT + "/login/cas"),
                "应回跳客户端的登录过滤路径:" + afterLogin.location());
        assertTrue(afterLogin.location().contains("ticket=ST"), "应携带服务票据 ST:" + afterLogin.location());

        // 4) 8085 验证 ST → 建立会话 → 首页;断言属性释放
        ItHttp.Resp home = browser.get(browser.get(afterLogin.location()).location());
        assertEquals(200, home.status());
        assertTrue(home.body().contains("已通过 CAS 单点登录"), home.body());
        assertTrue(home.body().contains("casdemo"), "principal 应展示 CAS 登录名:" + home.body());
        assertTrue(home.body().contains("displayName") && home.body().contains("样例用户"),
                "属性释放应包含 displayName→样例用户:" + home.body());
        assertTrue(home.body().contains("email"), "属性释放应包含 email:" + home.body());
        assertTrue(home.body().contains("username") && home.body().contains("casdemo"),
                "属性释放应包含 username→casdemo:" + home.body());
        assertTrue(home.body().contains("phone") && home.body().contains("13800138000"),
                "属性释放应包含 phone→13800138000:" + home.body());
        assertFalse(home.body().contains("password") || home.body().contains("$2a$"),
                "密码哈希绝不能释放给客户端:" + home.body());
        int usernameRow = home.body().indexOf("<td>username</td>");
        int displayNameRow = home.body().indexOf("<td>displayName</td>");
        assertTrue(usernameRow >= 0 && displayNameRow > usernameRow,
                "cas-client 属性表 username 应排在第一行:" + home.body());

        // 5) PT 演示:复用登录页会话与 CSRF,提交 /pt-call(PGT 已在 ST 验证时经 /callback.pgt 登记)
        ItHttp.Resp ptResp = browser.postForm(CLIENT + "/pt-call",
                "_csrf=" + URLEncoder.encode(extractCsrfOrEmpty(home.body()), StandardCharsets.UTF_8));
        assertEquals(200, ptResp.status(), "PT 演示应成功:" + ptResp.status() + ";body=" + ptResp.body());
        assertTrue(ptResp.body().contains("PT-"),
                "应展示已取得的代理票据(以 PT- 前缀脱敏):" + ptResp.body());
        assertTrue(ptResp.body().contains("principal") && ptResp.body().contains("casdemo"),
                "下游端点(链 B)展示的 principal 应仍是 casdemo:" + ptResp.body());

        // 6) SSO 复用(302 直达 ST 是本应用行为):登录已完成,再次匿名访问任一页(不带新工单)应仍已认证
        assertEquals(200, browser.get(CLIENT + "/").status(), "SSO 会话内重复访问应保持已登录");

        // 7) SLO:去 CAS 登出,客户端会话应被 CAS 推送摧毁(后台 logoutRequest,允许小窗口时间)
        ItHttp.Resp loggedOut = browser.get(CAS + "/logout");
        // cas.logout.redirect-url 配置后,登出完成即 302 跳回登录页(不再停在注销成功页)
        assertEquals(302, loggedOut.status(), "退出后应重定向到登录页:" + loggedOut.status());
        assertNotNull(loggedOut.location(), "退出重定向应带 Location");
        assertTrue(loggedOut.location().endsWith("/cas/login"), "退出后应跳到 /cas/login:" + loggedOut.location());
        assertEquals(200, browser.get(loggedOut.location()).status(), "退出后登录页应可达");
        boolean sessionDestroyed = false;
        for (int attempt = 0; attempt < 10 && !sessionDestroyed; attempt++) {
            ItHttp.Resp after = browser.get(CLIENT + "/");
            if (after.status() == 302 && after.location() != null
                    && after.location().startsWith(CAS + "/login")) {
                sessionDestroyed = true; // 被推登出后会话已销毁,回到 CAS 入口
            } else {
                Thread.sleep(300); // logoutRequest 后台投递的传播窗口
            }
        }
        assertTrue(sessionDestroyed, "CAS 推送 SLO 应摧毁 8085 本地会话(最终应是 302)");
    }

    /**
     * 两种 REST 能力联调:
     * <ol>
     *   <li>REST 票据 API(/v1/tickets):JDBC 账号换 TGT → 换 ST → /p3/serviceValidate 带属性 → 删除 TGT;</li>
     *   <li>REST 认证源:restdemo 只存在于 cas-client 的 /rest-auth/users/authenticate,
     *       经 CAS 的 cas.authn.rest[0] 认证后同样能换到 TGT/ST,且属性随票释放;</li>
     *   <li>错误凭据经 REST 接口应 401。</li>
     * </ol>
     */
    @Test
    void restfulTicketApiAndRestAuthenticationSourceFlow() throws Exception {
        String service = CLIENT + "/";

        // 1) REST 票据 API:JDBC 账号 casdemo 换 TGT
        ItHttp.Resp tgtResp = browser.postForm(CAS + "/v1/tickets",
                "username=" + enc(LOGIN_USER) + "&password=" + enc(LOGIN_PASSWORD));
        assertEquals(201, tgtResp.status(), "REST 创建 TGT 应 201:" + tgtResp.status() + ";body=" + tgtResp.body());
        assertNotNull(tgtResp.location(), "REST 创建 TGT 应返回 Location");
        String tgtId = tgtResp.location().substring(tgtResp.location().lastIndexOf('/') + 1);
        assertTrue(tgtId.startsWith("TGT-"), "TGT id 应以 TGT- 开头:" + tgtId);

        // TGT 换 ST
        ItHttp.Resp stResp = browser.postForm(tgtResp.location(), "service=" + enc(service));
        assertEquals(200, stResp.status(), "REST 换 ST 应 200:" + stResp.status() + ";body=" + stResp.body());
        String stId = stResp.body().trim();
        assertTrue(stId.startsWith("ST-"), "ST 应以 ST- 开头:" + stId);

        // ST 走标准 CAS 协议校验,应释放全部属性
        ItHttp.Resp validate = browser.get(CAS + "/p3/serviceValidate?service=" + enc(service)
                + "&ticket=" + enc(stId));
        assertEquals(200, validate.status(), "serviceValidate 应 200:" + validate.status());
        assertTrue(validate.body().contains("cas:authenticationSuccess"), "ST 校验应成功:" + validate.body());
        assertTrue(validate.body().contains("casdemo") && validate.body().contains("displayName")
                        && validate.body().contains("email") && validate.body().contains("phone"),
                "REST 票据验证应释放属性:" + validate.body());

        // 删除 TGT(DELETE /v1/tickets/{TGT}),随后状态查询应 404
        ItHttp.Resp deleted = browser.delete(tgtResp.location());
        assertEquals(200, deleted.status(), "REST 删除 TGT 应 200:" + deleted.status());
        assertEquals(404, browser.get(tgtResp.location()).status(), "已销毁 TGT 状态查询应 404");

        // 2) REST 认证源:restdemo 不在 JDBC,由 cas-client REST 用户服务认证
        ItHttp.Resp restTgt = browser.postForm(CAS + "/v1/tickets",
                "username=" + enc("restdemo") + "&password=" + enc(LOGIN_PASSWORD));
        assertEquals(201, restTgt.status(),
                "REST 认证源账号应能换到 TGT:" + restTgt.status() + ";body=" + restTgt.body());
        assertNotNull(restTgt.location());
        ItHttp.Resp restSt = browser.postForm(restTgt.location(), "service=" + enc(service));
        assertEquals(200, restSt.status(), "REST 认证源账号换 ST 应 200:" + restSt.status());
        String restStId = restSt.body().trim();
        assertTrue(restStId.startsWith("ST-"), "ST 应以 ST- 开头:" + restStId);

        ItHttp.Resp restValidate = browser.get(CAS + "/p3/serviceValidate?service=" + enc(service)
                + "&ticket=" + enc(restStId));
        assertEquals(200, restValidate.status());
        assertTrue(restValidate.body().contains("cas:authenticationSuccess"), "REST 认证源码 ST 校验应成功:" + restValidate.body());
        assertTrue(restValidate.body().contains("restdemo") && restValidate.body().contains("restdemo@example.local")
                        && restValidate.body().contains("13700137000"),
                "REST 认证源应释放 username/email/phone 属性:" + restValidate.body());
        assertEquals(200, browser.delete(restTgt.location()).status(), "REST 认证源 TGT 应可删除");

        // 3) 错误凭据:JDBC 失败 → REST 源 401 → 整体 401
        ItHttp.Resp bad = browser.postForm(CAS + "/v1/tickets",
                "username=" + enc("restdemo") + "&password=" + enc("wrong-password"));
        assertEquals(401, bad.status(), "错误凭据 REST 换票应 401:" + bad.status() + ";body=" + bad.body());
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** 解析登录页主表单:动作 + 全部隐藏域(execution、csrfToken 等)+ 用户名密码字段名。 */
    private static final Pattern HIDDEN =
            Pattern.compile("<input[^>]*type=\"hidden\"[^>]*name=\"([^\"]+)\"[^>]*value=\"([^\"]*)\"",
                    Pattern.CASE_INSENSITIVE);

    private Form parseForm(String html, String fallbackPageUrl, String pageUrl) {
        String action;
        Matcher m = Pattern.compile("<form[^>]*action=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE).matcher(html);
        if (m.find()) {
            // 表单 action 是相对路径(如 "login"):像浏览器一样以登录页 URL 为基准做
            // RFC 3986 相对解析,得到绝对 URL(注意基准须带 scheme,故用 pageUrl)
            action = URI.create(pageUrl).resolve(m.group(1).replaceAll("&amp;", "&")).toString();
        } else {
            action = fallbackPageUrl;
        }
        Map<String, String> hidden = new LinkedHashMap<>();
        Matcher hiddenMatcher = HIDDEN.matcher(html);
        while (hiddenMatcher.find()) {
            hidden.put(hiddenMatcher.group(1), htmlUnescape(hiddenMatcher.group(2)));
        }
        return new Form(action, hidden);
    }

    private static String extractCsrfOrEmpty(String html) {
        Matcher m = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        return m.find() ? htmlUnescape(m.group(1)) : "";
    }

    private static String htmlUnescape(String s) {
        return s.replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&lt;", "<").replace("&gt;", ">")
                .replace("&#x2F;", "/").replace("&amp;", "&");
    }

    /** 登录表单的提交载荷(隐藏域 + 账号)。 */
    private record Form(String action, Map<String, String> hiddenFields) {

        String post(String username, String password) {
            Map<String, String> all = new LinkedHashMap<>(hiddenFields);
            all.put("username", username);
            all.put("password", password);
            return all.entrySet().stream()
                    .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                            + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                    .reduce((a, b) -> a + "&" + b)
                    .orElse("");
        }
    }
}
