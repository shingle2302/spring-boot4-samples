package com.example.sb4.grpc;

import com.example.sb4.grpc.proto.HelloReply;
import com.example.sb4.grpc.proto.HelloRequest;
import com.example.sb4.grpc.proto.HelloServiceGrpc;
import io.grpc.stub.StreamObserver;

import org.springframework.grpc.server.service.GrpcService;

/**
 * 新特性⑩:gRPC 一等支持(Boot 4.1,底层为 Spring gRPC + io.grpc 1.84)。
 *
 * <p>Boot 4.1 之前:需要自己集成 grpc-spring-boot-starter(net.devh)并大量手写配置;
 * Boot 4.1:引入 starter-grpc-server 后,任何实现了 {@code BindableService}
 * 的 Bean(即生成的 ImplBase 子类,加 {@code @GrpcService})都会被自动挂到
 * gRPC 服务器上,默认监听 9090 端口(属性 spring.grpc.server.*)。
 */
@GrpcService
public class HelloGrpcService extends HelloServiceGrpc.HelloServiceImplBase {

    @Override
    public void sayHello(HelloRequest request, StreamObserver<HelloReply> responseObserver) {
        String message = "Hello, %s! (gRPC @ %s)".formatted(request.getName(), "spring-boot-grpc-server");
        responseObserver.onNext(HelloReply.newBuilder().setMessage(message).build());
        responseObserver.onCompleted();
    }
}
