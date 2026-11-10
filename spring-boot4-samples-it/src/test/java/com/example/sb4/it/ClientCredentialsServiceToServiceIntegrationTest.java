package com.example.sb4.it;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 二期:client_credentials 服务间调用全链路 —— resource 模块此前的测试用
 * JDK HttpServer stub 顶替了 token 端点;这里真起 oauth2-server(9000) +
 * oauth2-resource(8082),验证真实签发的 JWT 端到端:
 *
 * <ol>
 *   <li>token 端点:demo-service + client_secret_basic → 真实 RSA 签名的 JWT</li>
 *   <li>资源服务器:issuer 发现 → jwks 验签 → scope 授权矩阵(api.read 可读,api.write 才可写)</li>
 *   <li>/api/self 自调用闭环:匿名请求触发拦截器自发 token 调回受保护端点</li>
 * </ol>
 */
class ClientCredentialsServiceToServiceIntegrationTest {

    private static final String AUTH_SERVER = "http://localhost:9000";
    private static final String RESOURCE = "http://localhost:8082";
    private static final String SECRET = "Sb4Demo!2028";

    private static ConfigurableApplicationContext authServer;
    private static ConfigurableApplicationContext resourceServer;

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    @BeforeAll
    static void startApps() {
        authServer = EmbeddedApps.authorizationServer();
        resourceServer = EmbeddedApps.resourceServer();
    }

    @AfterAll
    static void stopApps() {
        if (resourceServer != null) {
            resourceServer.close();
        }
        if (authServer != null) {
            authServer.close();
        }
    }

    /** 直接向授权服务器要 token(demo-service,client_secret_basic)。 */
    private static Map<String, Object> token(String scope) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(AUTH_SERVER + "/oauth2/token"))
                .header("Authorization", "Basic " + Base64.getEncoder()
                        .encodeToString(("demo-service:" + SECRET).getBytes(StandardCharsets.UTF_8)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials&scope=" + scope))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), "token 端点应签发 token:" + response.body());
        return JSON.readValue(response.body(), Map.class);
    }

    @Test
    void tokenEndpointIssuesSignedJwtForKnownClient() throws Exception {
        Map<String, Object> json = token("api.read");
        String token = (String) json.get("access_token");
        assertTrue(token != null && token.chars().filter(c -> c == '.').count() == 2,
                "应为三段式 JWT:" + token);
        assertEquals("bearer", String.valueOf(json.get("token_type")).toLowerCase());
    }

    @Test
    void tokenEndpointRejectsWrongSecret() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(AUTH_SERVER + "/oauth2/token"))
                .header("Authorization", "Basic " + Base64.getEncoder()
                        .encodeToString(("demo-service:WRONG").getBytes(StandardCharsets.UTF_8)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials"))
                .build();
        assertEquals(401, HTTP.send(request, HttpResponse.BodyHandlers.ofString()).statusCode(),
                "错误 secret 应被拒绝");
    }

    @Test
    void resourceServerEnforcesScopeMatrixWithRealJwt() throws Exception {
        Map<String, Object> json = token("api.read");
        String token = String.valueOf(json.get("access_token"));

        // 读:合法 JWT 即可读
        HttpResponse<String> me = HTTP.send(HttpRequest.newBuilder(URI.create(RESOURCE + "/api/me"))
                .header("Authorization", "Bearer " + token).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, me.statusCode());
        assertTrue(String.valueOf(JSON.readValue(me.body(), Map.class).get("authorities"))
                        .contains("SCOPE_api.read"),
                "claims 应映射出 SCOPE_api.read:" + me.body());

        // 单读同端点同理
        HttpResponse<String> product = HTTP.send(HttpRequest.newBuilder(URI.create(RESOURCE + "/api/products/42"))
                .header("Authorization", "Bearer " + token).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, product.statusCode());

        // 写:api.read 不够 → 403(scope 授权矩阵由 Security 7 在方法/路径层面执行)
        HttpResponse<String> denied = HTTP.send(HttpRequest.newBuilder(URI.create(RESOURCE + "/api/products"))
                .header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, denied.statusCode(), "api.read 的 token 不可 POST /api/products");

        // api.write 放行
        Map<String, Object> writable = token("api.write");
        String writeToken = String.valueOf(writable.get("access_token"));
        HttpResponse<String> accepted = HTTP.send(HttpRequest.newBuilder(URI.create(RESOURCE + "/api/products"))
                .header("Authorization", "Bearer " + writeToken)
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, accepted.statusCode(), "api.write 的 token 可 POST");
        assertTrue(String.valueOf(accepted.body()).contains("\"created\":true"), "body: " + accepted.body());
    }

    @Test
    void resourceServerRejectsAnonymousAndForgedTokens() throws Exception {
        HttpResponse<String> anonymous = HTTP.send(HttpRequest.newBuilder(URI.create(RESOURCE + "/api/me"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(401, anonymous.statusCode(), "无 token 应 401");

        HttpResponse<String> forged = HTTP.send(HttpRequest.newBuilder(URI.create(RESOURCE + "/api/me"))
                .header("Authorization", "Bearer fake.jwt.token")
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(401, forged.statusCode(), "伪造 token 应 401(VS 验签/键不可用)");
        assertFalse(forged.body().contains("subject"), "不应泄漏 claims:" + forged.body());
    }

    @Test
    void selfCallClosesLoopAgainstRealAuthorizationServer() throws Exception {
        // 匿名触发:拦截器自己取 token → 调回受保护的 /api/products/42
        HttpResponse<String> self = HTTP.send(HttpRequest.newBuilder(URI.create(RESOURCE + "/api/self"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, self.statusCode(), "自调用闭环应成功:" + self.body());
        @SuppressWarnings("unchecked")
        Map<String, Object> body = JSON.readValue(self.body(), Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) body.get("result");
        assertEquals(42, ((Number) result.get("id")).intValue(),
                "闭环应实际取到受保护端点数据:" + body);
    }
}
