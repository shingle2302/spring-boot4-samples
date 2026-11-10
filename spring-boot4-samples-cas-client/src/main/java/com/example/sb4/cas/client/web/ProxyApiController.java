package com.example.sb4.cas.client.web;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.Map;

/**
 * 代理票据(PT)校验后的演示端点:链 B(/proxy-api/**)只认有效的 PT,
 * 认证 principal 即代理链上的最初用户(PGT 的持有人)。生产中这个端点代表
 * "真正要调的下游服务",通常会是另一个进程 —— 同舱部署便于教学演示与联调。
 */
@RestController
public class ProxyApiController {

    @GetMapping("/proxy-api/echo")
    public Map<String, Object> echo(Authentication auth) {
        return Map.of(
                "principal", String.valueOf(auth.getName()),
                "authorities", auth.getAuthorities().stream().map(Object::toString).toList(),
                "time", OffsetDateTime.now().toString());
    }
}
