package com.example.sb4.security;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;
import java.util.Map;

/**
 * 生产实践⑱:受保护 API 的演示端点。
 *
 * <p>{@code /security/me} 只放行 ADMIN 角色;规则集中在 {@link SecurityConfig}
 * 的一条链里审阅,Controller 不自行判断(单一事实源)。
 *
 * <p>防御式细节:入参用 {@link Principal}(Spring MVC 原生支持,从
 * request.getUserPrincipal() 解析),再窄化到 {@link Authentication} ——
 * 这样即使将来接入框架外的鉴权方式,端点本身也不会因空 principal 抛 500。
 *
 * <p>验证:
 * <pre>
 * curl -i http://localhost:8080/security/me                  # 401 (匿名)
 * curl -i -u admin:'Sb4Demo!2028' http://localhost:8080/security/me
 * </pre>
 */
@RestController
public class SecureMessageController {

    @GetMapping("/security/me")
    public Map<String, Object> me(Principal principal) {
        // Principal → Authentication 的窄化持有 null 分支:非 Security 体系的
        // Principal 实现也能安全返回,不会 500
        List<String> authorities = (principal instanceof Authentication auth)
                ? auth.getAuthorities().stream().map(Object::toString).toList()
                : List.of();
        return Map.of(
                "name", principal.getName(),
                "authorities", authorities,
                "note", "本端点由 SecurityFilterChain 的 hasRole('ADMIN') 保护");
    }
}
