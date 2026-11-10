package com.example.sb4.rpc;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import org.springframework.web.client.support.RestClientAdapter;

/**
 * 声明式客户端的装配:接口 → RestClient 适配器 → 代理 Bean。
 */
@Configuration(proxyBeanMethods = false)
public class RpcClientConfig {

    /** Boot 4 官方推荐的同步 HTTP 客户端(Boot 3.2 引入,Boot 4 为主力)。 */
    @Bean
    RestClient jsonPlaceholderClient() {
        return RestClient.builder()
                .baseUrl("https://jsonplaceholder.typicode.com")
                .build();
    }

    /**
     * 把 {@link TodoApiClient} 变成一个"本地方法式"的 RPC Bean:
     * TodoApiClientProxy → HTTP 请求 → JSON 反序列化为 record。
     */
    @Bean
    TodoApiClient todoApiClient(RestClient jsonPlaceholderClient) {
        RestClientAdapter adapter = RestClientAdapter.create(jsonPlaceholderClient);
        HttpServiceProxyFactory factory = HttpServiceProxyFactory.builderFor(adapter).build();
        return factory.createClient(TodoApiClient.class);
    }
}
