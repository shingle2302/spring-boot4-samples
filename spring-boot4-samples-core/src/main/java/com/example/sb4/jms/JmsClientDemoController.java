package com.example.sb4.jms;

import org.springframework.jms.core.JmsClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 新特性⑨:JmsClient —— Framework 7 仿照 JdbcClient / RestClient 推出的流式 JMS API,
 * 逐步替代 JmsTemplate。Boot 4 会自动配置一个 JmsClient Bean。
 *
 * <p>本示例使用内嵌 Artemis(pom 中的 starter-artemis + artemis-jakarta-server,
 * spring.artemis.mode 默认 embedded),队列名 demo.queue。
 *
 * <p>验证:
 * <pre>
 * curl -X POST 'http://localhost:8080/jms/send?text=hello-boot4'
 * curl 'http://localhost:8080/jms/receive'
 * </pre>
 */
@RestController
public class JmsClientDemoController {

    /** 用 ObjectProvider 让测试上下文(禁用了 JMS 自动配置)也能正常启动。 */
    private final ObjectProvider<JmsClient> jmsClient;

    public JmsClientDemoController(ObjectProvider<JmsClient> jmsClient) {
        this.jmsClient = jmsClient;
    }

    @PostMapping("/jms/send")
    public Map<String, Object> send(@RequestParam(defaultValue = "hello-boot4") String text) {
        JmsClient client = jmsClient.getObject();
        client.destination("demo.queue").send(text);
        return Map.of("sent", text, "destination", "demo.queue");
    }

    @GetMapping("/jms/receive")
    public Map<String, Object> receive() {
        JmsClient client = jmsClient.getObject();
        // receive(Class<T>) 直接返回 Optional<T>(已按目标类型转换的 payload),
        // 不再是 JmsTemplate 时代的 Message 对象
        return client.destination("demo.queue")
                .receive(String.class)
                .<Map<String, Object>>map(msg -> Map.of("received", msg))
                .orElseGet(() -> Map.of("received", "(队列空,先 POST /jms/send)"));
    }
}
