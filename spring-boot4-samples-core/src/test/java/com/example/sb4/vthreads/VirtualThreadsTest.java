package com.example.sb4.vthreads;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 新特性⑮:虚拟线程({@code spring.threads.virtual.enabled=true})验证。
 *
 * <p>用 RANDOM_PORT 启动完整 Tomcat(应用配置里已开启虚拟线程),
 * 经由 Boot 4 拆分后的 {@code TestRestTemplate}(新包
 * {@code org.springframework.boot.resttestclient},取代 Boot 3 的
 * {@code org.springframework.boot.test.web.client})在真实 servlet 线程上验证
 * 请求确实处理于虚拟线程。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // 缓存池友好:本测试不涉及 gRPC 服务器与 JMS Broker
        properties = {
                "spring.grpc.server.enabled=false",
                "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureTestRestTemplate
class VirtualThreadsTest {

    @Autowired
    private TestRestTemplate rest;

    @Test
    void requestHandledByVirtualThread() {
        var response = rest.getForEntity("/vthreads/info", VirtualThreadInfoView.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        VirtualThreadInfoView info = response.getBody();
        assertTrue(info != null && info.isVirtual,
                "开启 spring.threads.virtual.enabled 后,请求线程应为虚拟线程:" + info);
    }

    /** 避免直接依赖 Map 反序列化,用最小记录类型接一遍响应(Jackson 3 原生支持 record)。 */
    record VirtualThreadInfoView(String threadName, boolean isVirtual) {
    }
}
