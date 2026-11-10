package com.example.sb4.jms;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jms.core.JmsClient;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 新特性⑨:JmsClient(Framework 7)端到端验证。
 *
 * <p>本测试保留了 Artemis 自动配置(其余测试类都会排除它以避免 Broker 端口冲突),
 * 上下文会启动内嵌 Artemis,用 JmsClient 做 send → receive 的闭环。
 */
@SpringBootTest(properties = "spring.grpc.server.enabled=false")
class JmsClientTest {

    @Autowired
    private JmsClient jmsClient;

    @Test
    void sendAndReceiveThroughEmbeddedBroker() {
        jmsClient.destination("test.queue").send("msg-boot4");

        // receive(Class<T>) 返回 Optional<T>:直接拿到转换后的 payload
        String received = jmsClient.destination("test.queue")
                .receive(String.class)
                .orElseThrow();

        assertEquals("msg-boot4", received);
    }
}
