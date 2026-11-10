package com.example.sb4.oauth2.server;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 生产实践:内嵌授权服务器的自测(RANDOM_PORT 真实协议链)。
 *
 * <ul>
 *   <li>元数据端点(issuer 发现)匿名可达 —— SSO/resource 模块靠它自发现一切端点</li>
 *   <li>未带凭证调 token 端点 → 401;带 client_secret_basic 凭证 → 签出 JWT</li>
 * </ul>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class TokenEndpointTest {

    private static final String CLIENT_SECRET = "Sb4Demo!2028";

    @Autowired
    private RestTestClient rest;

    @Test
    void issuerMetadataIsDiscoverableAnonymously() {
        rest.get().uri("/.well-known/openid-configuration")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.issuer").isEqualTo("http://localhost:9000")
                .jsonPath("$.token_endpoint").isEqualTo("http://localhost:9000/oauth2/token")
                .jsonPath("$.jwks_uri").isEqualTo("http://localhost:9000/oauth2/jwks");
    }

    @Test
    void tokenEndpointRejectsAnonymous() {
        rest.post().uri("/oauth2/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body("grant_type=client_credentials&scope=api.read")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void clientCredentialsGrantsJwt() {
        var body = "grant_type=client_credentials&scope=api.read";

        rest.post().uri("/oauth2/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .header("Authorization", basic("demo-service", CLIENT_SECRET))
                .body(body)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.token_type").isEqualTo("Bearer")
                .jsonPath("$.access_token").isNotEmpty()
                .jsonPath("$.scope").isEqualTo("api.read");
    }

    @Test
    void wrongSecretIsRejected() {
        rest.post().uri("/oauth2/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .header("Authorization", basic("demo-service", "oops-not-right"))
                .body("grant_type=client_credentials&scope=api.read")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    private static String basic(String user, String password) {
        return "Basic " + Base64.getEncoder()
                .encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }
}
