package com.example.sb4.oauth2.resource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

/**
 * 生产实践:服务间调用 —— 用 client_credentials 自动取 token 调远端 API。
 *
 * <p>要点:
 * <ul>
 *   <li>{@link AuthorizedClientServiceOAuth2AuthorizedClientManager} 是"服务账号"
 *       场景的标准实现(无请求上下文,token 过期自动续签并缓存)</li>
 *   <li>Spring Security 7 内建 {@link OAuth2ClientHttpRequestInterceptor}:
 *       挂到 RestClient 上,每个请求自动取/续 token 并带 Bearer 头</li>
 *   <li>本模块用它调"自己"(localhost:8082 的 /api/**),构成可一键验证的闭环:
 *       没有授权服务器时整条链路报错,有授权服务器时验证成功 —— 正是资源服务器
 *       与服务间鉴权联动的真实写照</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class ServiceClientConfig {

    /** 固定的服务账号 registration id(与 oauth2-server 模块 yaml 里的 demo-service 对应)。 */
    public static final String DEMO_SERVICE_REGISTRATION_ID = "demo-service";

    @Bean
    OAuth2AuthorizedClientManager serviceAuthorizedClientManager(
            ClientRegistrationRepository clientRegistrations,
            OAuth2AuthorizedClientService authorizedClients) {

        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                clientRegistrations, authorizedClients);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                .clientCredentials()
                .build());
        return manager;
    }

    @Bean
    RestClient serviceClient(OAuth2AuthorizedClientManager manager) {
        OAuth2ClientHttpRequestInterceptor bearer = new OAuth2ClientHttpRequestInterceptor(manager);
        // 每个请求固定用 demo-service 这个 registration 取 token(也可以按 URL 路由)
        bearer.setClientRegistrationIdResolver(request -> DEMO_SERVICE_REGISTRATION_ID);
        return RestClient.builder()
                .requestInterceptor(bearer)
                .build();
    }
}
