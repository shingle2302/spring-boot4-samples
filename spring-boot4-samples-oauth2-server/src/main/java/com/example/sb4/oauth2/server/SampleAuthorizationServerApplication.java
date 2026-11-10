package com.example.sb4.oauth2.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 生产实践:内嵌 OAuth2 授权服务器(Spring Boot 4.1 + Spring Authorization Server,
 * 后者已并入 Spring Security 7,artifactId 为 spring-security-oauth2-authorization-server)。
 *
 * <p>整个"最小可用授权服务器"是纯配置驱动的(NSF:No Security Bean Written):
 * <ul>
 *   <li>Boot 的 {@code OAuth2AuthorizationServerWebSecurityConfiguration} 在检测到
 *       spring.security.oauth2.authorizationserver.client.* 配置后,自动装配两条
 *       SecurityFilterChain(授权服务器协议链 + formLogin 默认链)</li>
 *   <li>{@code OAuth2AuthorizationServerJwtAutoConfiguration} 自动生成 RSA JWK
 *       签发 JWT(注意:密钥在内存里,重启即换 —— 生产要换成固定证书,见 README)</li>
 *   <li>注册客户端直接写在 application.yml(demo-web=授权码+SSO 回调;demo-service=
 *       client_credentials 服务间调用)</li>
 * </ul>
 *
 * <p>端口约定为 9000,login/resource 模块的 issuer 都指向这里。
 * 端到端验证方式见模块 README 与 {@code TokenEndpointTest}。
 */
@SpringBootApplication
public class SampleAuthorizationServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(SampleAuthorizationServerApplication.class, args);
    }
}
