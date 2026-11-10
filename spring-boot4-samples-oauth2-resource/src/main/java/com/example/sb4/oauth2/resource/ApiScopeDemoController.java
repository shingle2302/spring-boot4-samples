package com.example.sb4.oauth2.resource;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 生产实践:资源服务器受保护 API 的演示端点。
 *
 * <p>授权矩阵(见 {@link ResourceServerSecurityConfig}):GET /api/** 只需合法 JWT,
 * POST /api/** 需要 SCOPE_api.write,/api/self 是服务间自调用演示(匿名触发,
 * 但它自己以客户端身份带着 token 调回受保护的 /api/products)。
 *
 * <p>验证:
 * <pre>
 * TOKEN=$(curl -s -u demo-service:'Sb4Demo!2028' http://localhost:9000/oauth2/token \
 *   -d 'grant_type=client_credentials&scope=api.read' | jq -r .access_token)
 * curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/products/42
 * curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/products   # 403
 * </pre>
 */
@RestController
public class ApiScopeDemoController {

    private final RestClient serviceClient;

    ApiScopeDemoController(RestClient serviceClient) {
        this.serviceClient = serviceClient;
    }

    /** 合法 JWT 即可读。 */
    @GetMapping("/api/products/{id}")
    public Map<String, Object> product(@PathVariable long id) {
        return Map.of(
                "id", id,
                "name", "product-" + id,
                "note", "请求已通过资源服务器的 JWT 验签");
    }

    /** 显示当前 token 的 claims 与映射出的权限(生产排障常用手段)。 */
    @GetMapping("/api/me")
    public Map<String, Object> me(Authentication authentication) {
        Jwt jwt = ((JwtAuthenticationToken) authentication).getToken();
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("subject", jwt.getSubject());
        response.put("claims", jwt.getClaims());
        response.put("authorities", authentication.getAuthorities().stream().map(Object::toString).toList());
        return response;
    }

    /** 需要 SCOPE_api.write;读 token 调它会被 403 拒绝。 */
    @PostMapping("/api/products")
    public Map<String, Object> create() {
        return Map.of("created", true, "note", "该端点要求 api.write scope");
    }

    /**
     * 服务间自调用闭环:/api/self 匿名可触发,但这里的 RestClient 以
     * client_credentials 从授权服务器取 token,再调回自己受保护的端点。
     */
    @GetMapping("/api/self")
    public Map<String, Object> selfCall(HttpServletRequest request) throws Exception {
        String selfBase = "http://localhost:" + request.getServerPort();
        try {
            var product = serviceClient
                    .get()
                    .uri(selfBase + "/api/products/42")
                    .retrieve()
                    .body(Map.class);
            return Map.of(
                    "loop", "client_credentials → 自调用 /api/products/42",
                    "result", product,
                    "selfStatus", HttpStatus.OK.value());
        } catch (Exception ex) {
            // 常见诱因:授权服务器(9000)没启动;此时应当显式失败而不是吞掉
            throw new IllegalStateException("服务间调用失败:检查 oauth2-server(9000)是否已启动。原始异常: " + ex, ex);
        }
    }
}
