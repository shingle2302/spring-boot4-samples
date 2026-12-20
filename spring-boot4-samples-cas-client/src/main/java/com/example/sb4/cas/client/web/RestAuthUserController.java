package com.example.sb4.cas.client.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 演示型 REST 用户服务:给 CAS 的 REST 认证源(cas.authn.rest[0].*)提供凭据校验端点。
 *
 * <p>契约(Apereo CAS 8.1 {@code RestAuthenticationHandler}):
 * <ul>
 *   <li>CAS 以 HTTP Basic Auth 发送 {@code username:password}(默认 POST,见 cas.authn.rest[0].method);</li>
 *   <li>校验通过返回 200 + CAS {@code SimplePrincipal} JSON(含 {@code @class}/{@code id}/{@code attributes},
 *       属性值为数组);</li>
 *   <li>凭据错误返回 401,账号不存在返回 404,CAS 分别映射为 FailedLoginException / AccountNotFoundException。</li>
 * </ul>
 *
 * <p>演示账号 {@code restdemo}(密码与仓库演示密语一致),刻意只存在于本服务、不在 CAS 的 JDBC 源中,
 * 用来证明 REST 认证源确实生效;生产环境把 CAS 的 URI 指到真实用户服务即可,本类仅作联调替身。
 */
@RestController
public class RestAuthUserController {

    /** 与 accounts.sql 相同的 BCrypt 哈希(Sb4Demo!2028),避免在源码里落明文密码。 */
    private static final String DEMO_PASSWORD_HASH = "$2a$10$acOuAmBCXrcaCrFQaBY2LOdNEtvkABSMeYk3IB9Tq7b4d9MaxhakS";

    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();

    private static final DemoAccount DEMO_ACCOUNT =
            new DemoAccount("restdemo", "样例 REST 用户", "restdemo@example.local", "13700137000");

    @PostMapping(value = "/rest-auth/users/authenticate", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> authenticate(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, "Basic ", 0, 6)) {
            return unauthorized();
        }
        String pair;
        try {
            pair = new String(Base64.getDecoder().decode(authorization.substring(6).trim()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return unauthorized();
        }
        int sep = pair.indexOf(':');
        if (sep <= 0) {
            return unauthorized();
        }
        String identifier = pair.substring(0, sep);
        String password = pair.substring(sep + 1);
        if (!DEMO_ACCOUNT.matchesIdentifier(identifier)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", "account_not_found"));
        }
        if (!PASSWORD_ENCODER.matches(password, DEMO_PASSWORD_HASH)) {
            return unauthorized();
        }

        // CAS SimplePrincipal 属性类型为 Map<String, List<Object>>;CAS 端 Jackson 开启了
        // 默认多态类型(DefaultTyping.NON_FINAL):Map 用 @class,List 值用 [类型, 值] 包装数组
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("@class", "java.util.LinkedHashMap");
        attributes.put("username", typedList(DEMO_ACCOUNT.username()));
        attributes.put("displayName", typedList(DEMO_ACCOUNT.displayName()));
        attributes.put("email", typedList(DEMO_ACCOUNT.email()));
        attributes.put("phone", typedList(DEMO_ACCOUNT.phone()));

        Map<String, Object> principal = new LinkedHashMap<>();
        principal.put("@class", "org.apereo.cas.authentication.principal.SimplePrincipal");
        principal.put("id", DEMO_ACCOUNT.username());
        principal.put("attributes", attributes);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(principal);
    }

    private static ResponseEntity<Map<String, Object>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"cas-rest-auth\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("error", "invalid_credentials"));
    }

    /** Jackson 多态类型下的 List 值:[具体类型, [值]]。 */
    private static List<Object> typedList(Object value) {
        return List.of("java.util.ArrayList", List.of(value));
    }

    private record DemoAccount(String username, String displayName, String email, String phone) {

        boolean matchesIdentifier(String identifier) {
            return username.equals(identifier) || email.equals(identifier) || phone.equals(identifier);
        }
    }
}
