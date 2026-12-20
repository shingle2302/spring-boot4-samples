# spring-boot4-samples:Spring Boot 4 相对于 3 的新特性示例

每个特性一个包(`com.example.sb4.*`),基于 **Spring Boot 4.2.1 + Spring Framework 7.1 / Java 21**。
启动后访问 <http://localhost:8080/> 可看到所有演示入口。

```bash
./mvnw spring-boot:run      # 启动
./mvnw test                 # 运行示例测试
```

> 项目锁定了 Maven Wrapper(3.9.11):系统 Maven 3.9.12 会触发
> protobuf-maven-plugin 的一个 Guice/Sisu 注入 bug
> (ascopes/protobuf-maven-plugin#853 同类症状),用 `./mvnw` 即可绕开。

| # | 特性 | 包 / 文件 | Boot 3 里的做法 → Boot 4 的做法 |
|---|------|-----------|--------------------------------|
| 1 | **原生 API 版本化** | `versioning` | 自己写 VersionCondition/ArgumentResolver → `@GetMapping(version = "1.0")` + `spring.mvc.apiversion.*` |
| 2 | **RPC 风格声明式 HTTP 客户端** | `rpc` | RestTemplate/WebClient 手写调用 → `@HttpExchange` 接口 + `HttpServiceProxyFactory`(HTTP Service Client) |
| 3 | **GraphQL** | `graphql` | 需要自选 Spring GraphQL 1.x 版本 → starter 内置 Spring GraphQL 2.0,`@QueryMapping` 等 |
| 4 | **JSON 引擎:Jackson 3** | `jackson` | `com.fasterxml.jackson` + `ObjectMapper` → `tools.jackson` + 不可变 `JsonMapper` |
| 5 | **框架级重试 / 限流** | `resilience` | 依赖 spring-retry / Resilience4j → Framework 7 原生 `@Retryable`、`@ConcurrencyLimit` |
| 6 | **空安全:JSpecify** | `nullsafety` | `org.springframework.lang` 自维护注解 → 包级 `@NullMarked` + `@Nullable`(jspecify 标准) |
| 7 | **BeanRegistrar 程序化注册** | `beans` | `BeanDefinitionRegistryPostProcessor` 手工代码 → Framework 7 `BeanRegistrar` 接口 |
| 8 | **模块化(Starter 拆分重命名)** | `pom.xml` | `spring-boot-starter-web` 一锅端 → starter 拆分为具体技术:`starter-webmvc`、`starter-jackson`、`starter-graphql` 等 |
| 9 | **`JmsClient` 流式 JMS 客户端** | `jms` | `JmsTemplate` + `MessageCreator` → Framework 7 `JmsClient`(仿 `JdbcClient`/`RestClient`),Boot 4 自动配置 |
| 10 | **gRPC 一等支持**(Boot 4.1 新增) | `grpc` + `src/main/proto` | 自己集成 `grpc-spring-boot-starter` → 官方 `spring-boot-starter-grpc-server/client`,`@GrpcService` + `@ImportGrpcClients` |
| 11 | **`RestTestClient` + `@MockitoBean`** | `src/test/.../httptest` | `MockMvc`/`TestRestTemplate`/`WebTestClient` 三套并存、`@MockBean` → Framework 7 统一 `RestTestClient` + `@MockitoBean` |
| 12 | **HTTP 客户端统一配置** | `httpclient` | 各客户端各自 new 工厂/设超时 → `spring.http.client.*` 统一配置,默认工厂改为 JDK `HttpClient` |
| 13 | **`HttpHeaders` API 重写** | `headers` | 包装 `MultiValueMap` 的老实现 → Framework 7 重写:`copyOf`、`getOrEmpty`、`EMPTY`、`isEmpty()/size()` |
| 14 | **`@NullUnmarked` 局部解除标记** | `unmarked` | 旧代码没有任何空安全注解 → JSpecify `@NullUnmarked` 整包"解除检查",与 `@NullMarked` 包无缝共存 |
| 15 | **虚拟线程全栈配置** | `vthreads` | 自建 ExecutorConfig/线程池 → `spring.threads.virtual.enabled=true` 一行,内嵌 Tomcat/@Async 全部切到虚拟线程 |
| 16 | **H2 Console 独立模块** | `h2console` + `pom.xml` | jar 在就生效 → 必须显式引入 `spring-boot-h2console`,否则控制台静默不加载 |
| 17 | **Actuator SBOM 端点** | `sbom/*.json` + application.yml | 无内建支持 → `GET /actuator/sbom/{id}`,按 CycloneDX/SPDX/Syft 媒体类型识别 |
| 18 | **生产实践:安全基线** | `security` | 引依赖即全放行 → Spring Security 7 一条 `SecurityFilterChain`:默认拒绝、无状态、Actuator 分层收权 |
| 19 | **生产实践:Actuator 分层管理** | `security` + application.yml | `include: *` 全暴露、`show-details: always` → 白名单暴露 + `when-authorized`,health 匿名、其余 ADMIN |
| 20 | **生产实践:Web 服务器性能基线** | application.yml | 默认配置 → `server.http2` + 响应压缩 + `server.shutdown: graceful` 优雅停机 |
| 21 | **生产实践:本地缓存** | `cache` | 手写 Map 缓存/每次直连 → `@Cacheable` + Caffeine,容量与过期走 `spring.cache.caffeine.spec` |
| 22 | **生产实践:入参校验** | `validation` | Controller 里手工 if → Jakarta Validation 3.1 注解 + `@Valid`,400 返回字段级明细 |

---

## 1. 原生 API 版本化(`versioning`)

同一个 URL,不同版本路由到不同方法、返回不同结构:

```bash
curl 'http://localhost:8080/api/products/1?api-version=1.0'   # {"id","name","price"}
curl 'http://localhost:8080/api/products/1?api-version=2.0'   # {"id","name","description","price","currency"}
curl 'http://localhost:8080/api/products'                      # 不标注 version 的方法对全版本兼容
```

关键代码:

```java
@GetMapping(value = "/{id}", version = "1.0")
public ProductV1 getV1(@PathVariable Long id) { ... }
```

两种启用方式(这里采用②,避免与注释掉的①重复):

```yaml
# ① 属性方式:application.yml
spring:
  mvc:
    apiversion:
      detect-supported: true          # 从注解自动识别可用版本
      required: false                 # 缺少版本号时是否强制 400
      use:
        query-parameter: api-version  # 也可换成 header / media-type-parameter / path-segment
```

```java
// ② 代码方式:versioning/ApiVersioningConfig.java
@Configuration(proxyBeanMethods = false)
public class ApiVersioningConfig implements WebMvcConfigurer {
    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer.useQueryParam("api-version")
                  .addSupportedVersions("1.0", "2.0")
                  .detectSupportedVersions(true)
                  .setVersionRequired(false);
    }
}
```

## 2. RPC 风格声明式 HTTP 客户端(`rpc`)

像 Feign/Dubbo 一样把远程 API 声明成 Java 接口,调用即发 HTTP:

```java
public interface TodoApiClient {
    @GetExchange("/todos/{id}")     // @HttpExchange 家族
    TodoDto findById(@PathVariable Long id);
}
```

装配一次(`restClientAdapter` + `HttpServiceProxyFactory`),所有地方直接注入 `TodoApiClient` 调用:

```bash
curl 'http://localhost:8080/rpc/todo?id=1'
```

## 3. GraphQL(`graphql`)

spring-boot-starter-graphql(Boot 4 模块化后的新拆分),Spring GraphQL 2.0:

```bash
curl -s http://localhost:8080/graphql -H 'Content-Type: application/json' -d '{"query":"{ books(first: 2) { id name author { name } } }"}'
# GraphiQL 调试页: http://localhost:8080/graphiql
```

Schema 在 `src/main/resources/graphql/schema.graphqls`(Boot 默认扫描位置),
Controller 里用 `@QueryMapping` / `@SchemaMapping` 声明解析器。

## 4. Jackson 3(`jackson`)

- 包名:`com.fasterxml.jackson.**` → `tools.jackson.**`
- `ObjectMapper` → 不可变的 `JsonMapper`(builder 构建)
- Boot 4 默认消息转换器已切换到 Jackson 3:record 构造器原生反序列化、java.time 输出 ISO-8601

```bash
curl http://localhost:8080/jackson/order          # 默认转换器:Instant 输出 ISO-8601
curl http://localhost:8080/jackson/order-pretty   # 程序化使用不可变 JsonMapper
curl -X POST http://localhost:8080/jackson/order -H 'Content-Type: application/json' \
     -d '{"orderId":"o-2","amount":88.5,"paidAt":"2026-10-30T10:15:30Z"}'
```

## 5. 框架级重试与并发限流(`resilience`)

Framework 7 把 Spring Retry 的核心吸收进 `org.springframework.resilience.annotation`:

```java
@Retryable(value = FlakyPaymentException.class, maxRetries = 3, delay = 200, multiplier = 1.5)
public ChargeResult charge(String orderId) { ... }

@ConcurrencyLimit(2)   // 并发限流,溢出默认 BLOCK 排队(可选 REJECT)
public String prepare(String orderLine, long workMillis) { ... }
```

注意:参数是 `maxRetries`(重试次数,总调用 = maxRetries + 1),不再是旧 spring-retry 的 `maxAttempts`;
`delay`/`timeout` 等所有时间参数统一默认毫秒。

```bash
curl 'http://localhost:8080/resilience/charge?orderId=510'     # 前 2 次失败,第 3 次成功
for i in 1 2 3 4 5; do curl -s "http://localhost:8080/resilience/work/$i?workMillis=500" & done
curl http://localhost:8080/resilience/limit-stats               # 同刻并发 ≤ 2
```

## 6. JSpecify 空安全(`nullsafety`)

package-info 上标注 `@NullMarked` 后,整个包默认非空,可空必须显式 `@Nullable`:

```bash
curl 'http://localhost:8080/nullsafety/greet?name=opencode'
curl 'http://localhost:8080/nullsafety/greet?name=opencode&nickname=GLM'
```

## 7. BeanRegistrar(`beans`)

程序化注册 Bean 的官方轻量接口(以前要写 `BeanDefinitionRegistryPostProcessor`):

```java
public class SampleBeansRegistrar implements BeanRegistrar {
    @Override
    public void register(BeanRegistry registry, Environment env) {
        registry.registerBean("appStartedAt", Instant.class, spec -> spec.supplier(ctx -> Instant.now()).lazyInit());
    }
}
```

主类 `@Import(SampleBeansRegistrar.class)` 即生效:

```bash
curl http://localhost:8080/beans
```

## 8. 模块化:pom.xml 里的 starter 变化

| Boot 3 | Boot 4 |
|--------|--------|
| spring-boot-starter-web | spring-boot-starter-webmvc(WebFlux 才用 starter-webflux) |
| (混杂在 web 内) | spring-boot-starter-jackson、spring-boot-starter-graphql 等按需单独引入 |
| (jar 在就能自动配置 Flyway 等) | 需要显式 starter 如 spring-boot-starter-flyway |
| spring-boot-starter-test 全家桶 | 按技术拆分,如 spring-boot-starter-webmvc-test |

升级过渡期可以用 `spring-boot-autoconfigure-classic` 恢复"老的大一统"自动装配。

## 9. `JmsClient`:流式 JMS 客户端(`jms`)

Framework 7 新增 `org.springframework.jms.core.JmsClient`,链式 API 与 `JdbcClient`/`RestClient` 对齐,
Boot 4 检测到 `ConnectionFactory` 后自动配置该 Bean。`receive(Class<T>)` 直接返回 **`Optional<T>`**
(已按目标类型转换的 payload),不再像 `JmsTemplate` 那样返回 `Message` 再自己 `getPayload()`。

本示例用内嵌 Artemis(pom 中 `spring-boot-starter-artemis` + `artemis-jakarta-server`,
注意后者的 groupId 已迁移为 `org.apache.artemis`):

```bash
curl -X POST 'http://localhost:8080/jms/send?text=hello-boot4'
curl 'http://localhost:8080/jms/receive'      # {"received":"hello-boot4"}
```

```java
jmsClient.destination("demo.queue").send("hello-boot4");

jmsClient.destination("demo.queue")
         .receive(String.class)               // Optional<String>,payload 已转换
         .ifPresent(System.out::println);
```

> `receive(Class)` 返回的是 `Optional<T>`(直接是消息体),不是 `JmsTemplate` 的 `Message`
> ——也就不需要再 `getPayload()`。

## 10. gRPC 一等支持(Boot 4.1,`grpc`)

Boot 4.1 之前要自己集成第三方 `grpc-spring-boot-starter`;现在官方提供
`spring-boot-starter-grpc-server` / `-client`(底层 Spring gRPC 1.1 + grpc-java 1.84)。

- `.proto` 放在 `src/main/proto/hello.proto`
- 代码生成用 `io.github.ascopes:protobuf-maven-plugin`,版本由 Boot BOM 管理,
  `spring-boot-starter-parent` 已预置 protoc 版本与 `generate` goal,**无需写 `<executions>`**
- 服务端:`@GrpcService`(org.springframework.grpc.server.service)+ 生成的 `ImplBase`
- 客户端:主类 `@ImportGrpcClients(target = "hello", types = ...BlockingStub.class)`,
  地址由 `spring.grpc.client.channel.hello.target` 指定

```bash
curl 'http://localhost:8080/grpc/hello?name=opencode'    # REST → gRPC 自调用
grpcurl -d '{"name":"Spring"}' -plaintext localhost:9090 HelloService.SayHello
```

```yaml
spring:
  grpc:
    server:
      port: 9090
    client:
      channel:
        hello:
          target: static://localhost:9090
```

> 构建提示:插件版本由 Boot BOM 管理,spring-boot-starter-parent 已预置 protoc、
> grpc-java 插件与 `generate` goal(见 spring-boot-starter-parent 4.2.1 的
> pluginManagement),**无需再写 `<configuration>` / `<executions>`**。
> 注意:Maven 3.9.12 会触发插件加载失败(见 README 开头的说明),项目已用 `./mvnw` 锁定 3.9.11。

## 11. `RestTestClient` + `@MockitoBean`(`src/test/.../httptest`)

- `RestTestClient`(`org.springframework.test.web.servlet.client`)是 Framework 7 的统一测试客户端,
  MVC 与 WebFlux 共用一套 fluent API,逐步取代 `WebTestClient`/`TestRestTemplate`;
  Boot 侧加 `@AutoConfigureRestTestClient` 即注入(MOCK 环境下自动绑定 `MockMvc`)。
- `@MockitoBean`(`org.springframework.test.context.bean.override.mockito`)取代 Boot 3 的 `@MockBean`
  (后者已删除),按类型替换容器里的真实 Bean。

```java
@SpringBootTest
@AutoConfigureRestTestClient
class RestTestClientAndMockitoBeanTest {

    @Autowired RestTestClient restTestClient;

    @MockitoBean GreetingService greetingService;   // 替换真实 Bean

    @Test
    void demo() {
        when(greetingService.greet(eq("opencode"), any())).thenReturn("mocked-greeting");
        restTestClient.get().uri("/nullsafety/greet?name=opencode")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.result").isEqualTo("mocked-greeting");
    }
}
```

## 12. HTTP 客户端统一配置(`httpclient`)

Boot 4 把 `RestClient`/`RestTemplate`/`WebClient`/`@HttpExchange` 客户端的工厂选择、
超时、重定向、SSL Bundle 收拢到统一属性,且默认工厂由 `SimpleClientHttpRequestFactory`
改为 **JDK `HttpClient`**:

```yaml
spring:
  http:
    client:
      connect-timeout: 3s
      read-timeout: 10s
      redirects: follow
    clients:
      imperative:
        factory: jdk          # jdk / http-components / jetty
    serviceclient:            # 仅作用于 @HttpExchange 声明式客户端
      connect-timeout: 1s
```

Boot 自动配置的 `RestClient.Builder` 已带上这些设置,直接注入即可:

> 模块化的"代价":`RestClient`/`RestTemplate` 的自动配置在 `spring-boot-restclient`
> 模块里(顺便带入 `spring-boot-http-client`,即 `spring.http.client.*` 属性),
> **starter-webmvc 不会自动带它,需要显式依赖**——这正是第 8 节说的 Boot 4 模块化策略。

```bash
curl 'http://localhost:8080/httpclient/self-call'
```

## 13. `HttpHeaders` API 重写(`headers`)

Framework 7 重写了 `HttpHeaders` 的实现,不再简单包一层 `MultiValueMap`:

```java
HttpHeaders snapshot = HttpHeaders.copyOf(headers);      // 新增拷贝工厂
List<String> trace = snapshot.getOrEmpty("x-trace-id");  // 取不到返回空 List,不抛异常
boolean empty = snapshot.isEmpty();
int count = snapshot.size();
```

```bash
curl -H 'X-Trace-Id: 42' -H 'x-custom: a' http://localhost:8080/headers/echo
# {"traceId":"42","headerCount":"...","isEmpty":"false", ...}
```

## 14. `@NullUnmarked`:局部解除空安全标记(`unmarked`)

Framework 7 全面拥抱 JSpecify 的另一半:`@NullMarked` 让包默认非空,
`@NullUnmarked` 则把一段代码区域**显式回退到"未检查"状态**,专为对接
旧代码 / 未迁移的第三方 API 设计:

```java
// unmarked/package-info.java:本包整体 @NullUnmarked
@NullUnmarked
package com.example.sb4.unmarked;

import org.jspecify.annotations.NullUnmarked;
```

包内的"旧风格"代码可以自然返回 `null`,不需要 `@Nullable`,编译器不再
做空值流动检查;调用方(如 `nullsafety` 包)需要自行防御。
同一个应用里可以"全区 `@NullMarked`、个别旧包 `@NullUnmarked`"渐进迁移。

```bash
curl 'http://localhost:8080/unmarked/tidy?text=hello'
curl 'http://localhost:8080/unmarked/tidy'          # 未传参 → tidyOutside:"null"
```

> 小坑:`package-info.java` 里 `package` 声明要写在 `import` **之前**,
> 与普通 Java 文件相反;而且注解必须真实标注在 package 上,只 import 不标注不生效。

## 15. 虚拟线程全栈配置(`vthreads`)

一行属性,内嵌 Tomcat 的请求处理线程、`@Async`/`@Scheduled` 任务执行器、
阻塞式 JDBC/JMS/HTTP 客户端全部切到虚拟线程(基线 Java 21,Loom 已 GA):

```yaml
spring:
  threads:
    virtual:
      enabled: true
```

```bash
curl http://localhost:8080/vthreads/info
# {"isVirtual":true,"threadName":"tomcat-handler-0",...}
```

测试侧(`VirtualThreadsTest`)用 RANDOM_PORT + `TestRestTemplate`
(Boot 4 已迁至新包 `org.springframework.boot.resttestclient`)验证真实
servlet 请求就处理在虚拟线程上。

## 16. H2 Console 独立模块(`h2console` + `pom.xml`)

Boot 4 把 H2 控制台从 autoconfigure 大包里独立成 `spring-boot-h2console` 模块:
**不显式引入它,即使 classpath 上有 H2,`/h2-console` 也静默不生效**。

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-h2console</artifactId>
</dependency>
<dependency>
    <groupId>com.h2database</groupId>
    <artifactId>h2</artifactId>
</dependency>
```

```yaml
spring:
  h2:
    console:
      enabled: true
      path: /h2-console
```

浏览器打开 <http://localhost:8080/h2-console>。

## 17. Actuator SBOM 端点(`application.yml` + `resources/sbom`)

Boot 4 的 `spring-boot-starter-actuator` 新增 `org.springframework.boot.actuate.sbom`
包,可按 ID 直接吐出打包产物内嵌的 SBOM 文件:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,cache,sbom   # 生产实践⑲:白名单收敛
  endpoint:
    sbom:
      application:
        location: classpath:sbom/cyclonedx.json     # 真实项目由 cyclonedx-maven-plugin 生成
        media-type: application/vnd.cyclonedx+json  # 可识别 cyclonedx / spdx / syft
```

```bash
# Boot 4 里 SBOM 端点已被安全基线收进 ADMIN 角色,需要 Basic 凭证
curl -u admin:'Sb4Demo!2028' http://localhost:8080/actuator/sbom/application   # 返回 CycloneDX JSON 文档
```

## 18. 生产实践:安全基线(`security`)

Boot 4 里 Spring Security 7 的声明方式不变,但生产语义要按"API 服务"来配置
(见 `security/SecurityConfig.java`,策略全部集中在一条链里审阅):

- **默认拒绝**:没显式放行的路径一律 `anyRequest().denyAll()`,宁缺勿滥
- **无状态** + CSRF 关闭:REST API 用 Basic/令牌鉴权,不落服务端会话
- **Actuator 分层**:`/actuator/health/**` 匿名(K8s liveness/readiness 探针),
  其余 `/actuator/**` 与演示的 `/security/**` 需 `ADMIN` 角色
- **H2 Console** 放行 + `frameOptions(sameOrigin)`(否则页面白屏);生产环境应整套移除
- 演示身份来自 `spring.security.user.*`,密码走环境变量:

```bash
export SB4_ADMIN_PASSWORD='Sb4Demo!2028'   # 生产环境必须覆盖默认值
./mvnw spring-boot:run

curl -i http://localhost:8080/security/me                       # 401(匿名)
curl -i -u admin:'Sb4Demo!2028' http://localhost:8080/security/me  # 200 + 身份信息
```

> 生产实践提示:演示用户只适合 demo;真实项目应改接 IdP / JWT /
> OAuth2 Resource Server,且不要把明文密码提交进仓库。

## 19. 生产实践:Actuator 生产分层(`security` + `application.yml`)

暴露面收敛 + 详情分级,两件事一起做:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,cache,sbom   # 白名单,不用 "*"
  endpoint:
    health:
      show-details: when-authorized   # 匿名只见 UP/DOWN,管理员看组件明细
```

配合 `SecurityConfig` 的授权规则:`health` 匿名可探活,其余管理端点要 ADMIN:

```bash
curl -i http://localhost:8080/actuator/health                # 200,但不含 diskSpace 等明细
curl -i http://localhost:8080/actuator/metrics               # 401
curl -u admin:'Sb4Demo!2028' http://localhost:8080/actuator/metrics   # 200
```

## 20. 生产实践:Web 服务器性能基线(`application.yml`)

```yaml
spring:
  lifecycle:
    timeout-per-shutdown-phase: 20s   # 优雅停机最长等待

server:
  http2:
    enabled: true                    # HTTP/2(Tomcat h2c 升级与 TLS+ALPN)
  compression:
    enabled: true                    # 响应压缩
    mime-types: application/json,application/xml,text/html,text/plain,text/css
    min-response-size: 1KB
  shutdown: graceful                 # 滚动发布时保护进行中的请求
```

> 项目同时开着 `spring.threads.virtual.enabled=true`(第 15 项);注意虚拟线程
> 模式下 Tomcat 线程池参数(`server.tomcat.threads.*`)基本退化为兜底值,
> 由虚拟线程调度承担并发。

## 21. 生产实践:本地缓存 `@Cacheable` + Caffeine(`cache`)

Boot 4 的模块化管理下需引入 `spring-boot-starter-cache` + `caffeine`
(版本由 BOM 管理);`@EnableCaching` 显式开启后,Boot 才会装配 CacheManager:

```yaml
spring:
  cache:
    type: caffeine
    caffeine:
      spec: maximumSize=200,expireAfterWrite=60s   # 容量上限 + 写后过期,两条铁律
```

```bash
curl http://localhost:8080/cache/products/A001    # 第一次:真实慢查询(~150ms)
curl http://localhost:8080/cache/products/A001    # 第二次:命中缓存
curl http://localhost:8080/cache/stats            # backingStoreInvocations=1
```

## 22. 生产实践:入参校验(`validation`)

`spring-boot-starter-validation` 带来 Jakarta Validation 3.1(Boot 4 / Jakarta EE 11 基线)。
校验声明绑定在 record 数据模型上,HTTP/gRPC/定时任务共用同一契约:

```java
public record CreateOrderRequest(
        @NotBlank @Pattern(regexp = "sku-[0-9a-z\\-]+") String sku,
        @Positive @Max(value = 999) int quantity,
        @Min(0) @Max(89) Integer channelTick) { }

@PostMapping("/validation/orders")
public Map<String, Object> create(@Valid @RequestBody CreateOrderRequest request) { ... }
```

校验失败统一翻译成客户端友好的 JSON(字段级明细),不暴露堆栈:

```bash
curl -X POST http://localhost:8080/validation/orders -H 'Content-Type: application/json' \
     -d '{"sku":"PIZZA","quantity":0}'
# 400 {"type":"validation-failed","errors":[{"field":"sku","message":"..."},{"field":"quantity","message":"..."}]}

curl -X POST http://localhost:8080/validation/orders -H 'Content-Type: application/json' \
     -d '{"sku":"sku-a1","quantity":3,"channelTick":7}'    # 200 + 订单号
```

---

### 升级 Java / 版本说明

- 基线 Java SE 17,官方推荐 21/25 LTS(本示例用 21)
- Spring Framework 7.0.x、Spring GraphQL 2.0.x、Jackson 3.1.x(K2 亦同)
- Jakarta EE 11(Servlet 6.1 等)

### 生产实践备忘(18~22)

- **密钥不入仓库**:演示密码 `Sb4Demo!2028` 仅为默认值,启动时用
  `SB4_ADMIN_PASSWORD` 环境变量覆盖;真实项目接 IdP/JWT
- **开发便利项生产移除/关闭**:H2 Console(第 16 项)、GraphiQL(第 3 项)
- **gRPC 生产必须 TLS**:`spring.grpc.server.ssl.bundle` 指向一个
  `spring.ssl.bundle.*` 定义的证书,客户端通道对应配置信任库
- **SBOM 建议真实化**:用 `cyclonedx-maven-plugin` 在 package 阶段生成,
  替代本示例的手写样例(第 17 项注释)

### 更多可以继续尝试的 Boot 4 / Framework 7 能力

- **`spring.http.serviceclient.*`**:仅作用于 `@HttpExchange` 声明式客户端的专属配置组
- **`spring-boot-autoconfigure-classic`**:临时恢复 Boot 3 式的大一统自动装配,便于渐进升级
- **各技术 `*-test` starter**:`spring-boot-starter-grpc-test`、`spring-boot-starter-artemis-test` 等提供 in-process / Testcontainers 支持
- **会话模块**:`spring-boot-session-data-redis` 等 session 子模块同样按技术拆分
- **`cyclonedx-maven-plugin`**:与第 17 项配套,在 package 阶段把真实 SBOM 打进 jar

