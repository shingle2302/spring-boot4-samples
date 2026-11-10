package com.example.sb4;

import com.example.sb4.beans.SampleBeansRegistrar;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.client.ImportGrpcClients;

/**
 * Spring Boot 4(基于 Spring Framework 7 / Jakarta EE 11)新特性示例入口。
 *
 * <p>每个特性独立一个包,对应关系见 README.md:
 * <ul>
 *   <li>{@code versioning}   ① 原生 API 版本化(@GetMapping(version = ...))</li>
 *   <li>{@code rpc}          ② 声明式 HTTP Service 客户端(@HttpExchange,RPC 风格)</li>
 *   <li>{@code graphql}      ③ GraphQL(Spring GraphQL 2.0)</li>
 *   <li>{@code jackson}      ④ JSON 默认引擎升级为 Jackson 3(tools.jackson)</li>
 *   <li>{@code resilience}   ⑤ 框架级重试/并发限流(@Retryable / @ConcurrencyLimit)</li>
 *   <li>{@code nullsafety}   ⑥ 空安全统一为 JSpecify(@NullMarked)</li>
 *   <li>{@code beans}        ⑦ BeanRegistrar 程序化注册 Bean</li>
 *   <li>pom 与 README 中    ⑧ 模块化:starter 拆分与重命名(web→webmvc 等)</li>
 *   <li>{@code jms}          ⑨ JmsClient 流式 JMS 客户端(Framework 7)</li>
 *   <li>{@code grpc}         ⑩ gRPC 一等支持(Boot 4.1 新增)</li>
 *   <li>test 里             ⑪ RestTestClient + @MockitoBean(Framework 7 / Boot 4)</li>
 *   <li>{@code httpclient}   ⑫ HTTP 客户端统一配置(spring.http.client.*)</li>
 *   <li>{@code headers}      ⑬ HttpHeaders API 重写(Framework 7)</li>
 *   <li>{@code unmarked}     ⑭ @NullUnmarked 局部解除空安全标记(JSpecify)</li>
 *   <li>{@code vthreads}     ⑮ 虚拟线程全栈配置(spring.threads.virtual.enabled)</li>
 *   <li>{@code h2console}    ⑯ H2 Console 独立模块(spring-boot-h2console)</li>
 *   <li>(tests)             ⑰ Actuator SBOM 端点(spring-boot-starter-actuator)</li>
 *   <li>{@code security}     ⑱/⑲ 安全基线 + Actuator 分层管理(Spring Security 7)</li>
 *   <li>application.yml     ⑳ 性能基线(HTTP/2、压缩、优雅停机)</li>
 *   <li>{@code cache}        ㉑ 本地缓存 @Cacheable + Caffeine</li>
 *   <li>{@code validation}   ㉒ 入参校验(Jakarta Validation 3.1)</li>
 * </ul>
 *
 * <p>{@code @Import} 会让 Framework 7 新增的 {@link SampleBeansRegistrar} 参与定义注册;
 * {@code @ImportGrpcClients} 则把 .proto 生成的 Stub 注册为 gRPC 客户端 Bean(⑩)。
 */
@SpringBootApplication
@Import({SampleBeansRegistrar.class})
@ImportGrpcClients(target = "hello", types = com.example.sb4.grpc.proto.HelloServiceGrpc.HelloServiceBlockingStub.class)
public class SpringBoot4SamplesApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpringBoot4SamplesApplication.class, args);
    }
}
