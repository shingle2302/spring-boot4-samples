package com.example.sb4.grpc;

import com.example.sb4.grpc.proto.HelloRequest;
import com.example.sb4.grpc.proto.HelloServiceGrpc;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 新特性⑩:gRPC(Boot 4.1)端到端验证。
 *
 * <p>{@code @SpringBootTest} 启动的上下文会自动开启内嵌 gRPC 服务器(默认 :9090),
 * 阻塞 stub(连接通道 hello,target 指向 localhost:9090)直接调用;
 * 这是真实的 gRPC 网络通信。
 */
@SpringBootTest(
        // 本测试启用 gRPC 服务器(默认),但要排除 Artemis/JMS 自动配置:
        // 其他测试类会各自启动内嵌 Broker,避免上下文缓存期间争用 61616 端口
        properties = "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration")
class HelloGrpcEndToEndTest {

    @Autowired
    private HelloServiceGrpc.HelloServiceBlockingStub helloStub;

    @Test
    void roundTripThroughGrpcServer() {
        var reply = helloStub.sayHello(HelloRequest.newBuilder().setName("gRPC 测试").build());
        assertTrue(reply.getMessage().contains("Hello, gRPC 测试!"));
    }
}
