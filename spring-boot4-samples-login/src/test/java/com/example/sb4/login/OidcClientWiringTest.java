package com.example.sb4.login;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 生产实践:SSO(oauth2Login)客户端注册 wiring 自检(离线,不依赖授权服务器)。
 *
 * <p>顺带校验配置一致性:registration 与 oauth2-server 模块 yaml 里的 demo-web
 * 是同一个 client-id,PKCE 公共客户端(client-authentication-method=none)。
 */
@SpringBootTest
class OidcClientWiringTest {

    @Autowired
    private ClientRegistrationRepository registrations;

    @Test
    void demoWebClientRegistrationMatchesEmbeddedAuthorizationServer() {
        ClientRegistration demoWeb = registrations.findByRegistrationId("demo-web");
        assertNotNull(demoWeb);
        assertEquals("demo-web", demoWeb.getClientId());
        assertEquals(ClientAuthenticationMethod.NONE,
                demoWeb.getClientAuthenticationMethod());
        assertEquals(AuthorizationGrantType.AUTHORIZATION_CODE,
                demoWeb.getAuthorizationGrantType());
        // provider 端点显式指向 oauth2-server 模块(端口 9000)
        assertEquals("http://localhost:9000/oauth2/authorize", demoWeb.getProviderDetails().getAuthorizationUri());
        assertEquals("http://localhost:9000/oauth2/token", demoWeb.getProviderDetails().getTokenUri());
        assertEquals("sub", demoWeb.getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName());
    }
}
