package com.example.sb4.grpc;

import com.example.sb4.grpc.proto.HelloReply;
import com.example.sb4.grpc.proto.HelloServiceGrpc;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 从 REST 侧调用本应用的 gRPC 服务(自调用 round-trip):
 * 注入的是 {@code @ImportGrpcClients} 为我们注册的 BlockingStub(见主类),
 * 通道名为 hello,真实地址由 spring.grpc.client.channel.hello.target 指定。
 *
 * <p>验证:
 * <pre>
 * curl 'http://localhost:8080/grpc/hello?name=opencode'
 * # 等价的独立 gRPC 客户端:
 * grpcurl -d '{"name":"Spring"}' -plaintext localhost:9090 HelloService.SayHello
 * </pre>
 */
@RestController
public class HelloGrpcController {

    private final HelloServiceGrpc.HelloServiceBlockingStub helloStub;

    public HelloGrpcController(HelloServiceGrpc.HelloServiceBlockingStub helloStub) {
        this.helloStub = helloStub;
    }

    @GetMapping("/grpc/hello")
    public Map<String, Object> hello(@RequestParam(defaultValue = "world") String name) {
        HelloReply reply = helloStub.sayHello(
                com.example.sb4.grpc.proto.HelloRequest.newBuilder().setName(name).build());
        return Map.of(
                "message", reply.getMessage(),
                "via", "spring-boot-starter-grpc-client (@ImportGrpcClients 注册的 stub)");
    }
}
