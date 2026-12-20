# spring-boot4-samples(Maven 多模块)

Spring Boot **4.2.1**(Spring Framework 7.1 / Spring Security 7.2 / Java 25)多模块示例工程:
一个底层特性模块(见 `spring-boot4-samples-core/README.md`,共 22 篇初中级知识点)+ 四个"生产实践"模块,分别演示 SSO 登录、内嵌 OAuth2 授权服务器、JWT 资源服务器与响应式全栈。

## 模块索引

| 模块 | 端口 | 演示内容 | 单独运行 |
|---|---|---|---|
| `spring-boot4-samples-core` | 8080 | 初中级循环:22 篇特性示例(依赖注入、Web MVC、JPA、缓存、消息、可观测……),逐条讲解见其 README | `./mvnw -f spring-boot4-samples-core/pom.xml spring-boot:run` |
| `spring-boot4-samples-oauth2-server` | 9000 | **内嵌 OAuth2 授权服务器**(Spring Authorization Server 已并入 Spring Security 7):零 Bean 纯 yaml 配置,签发 JWT,预先注册两个客户端 | `./mvnw -f spring-boot4-samples-oauth2-server/pom.xml spring-boot:run` |
| `spring-boot4-samples-login` | 8081 | **双模式登录**:一条安全链同时提供 `formLogin()`(本地表单,NoSSO)与 `oauth2Login()`(OIDC 授权码,SSO 到 9000),CSRF 全流程演示 | `./mvnw -f spring-boot4-samples-login/pom.xml spring-boot:run` |
| `spring-boot4-samples-oauth2-resource` | 8082 | **JWT 资源服务器**:入站 `oauth2ResourceServer().jwt()` 校验 scope;出站用 Security 7 内建 `OAuth2ClientHttpRequestInterceptor` 以 client_credentials 自行取 token 调用服务间接口 | `./mvnw -f spring-boot4-samples-oauth2-resource/pom.xml spring-boot:run` |
| `spring-boot4-samples-reactive` | 8083 | **响应式三合一**:WebFlux(Netty)+ R2DBC(H2 内存库,schema.sql 初始化)+ 响应式 WebSocket(echo + 定时推流) | `./mvnw -f spring-boot4-samples-reactive/pom.xml spring-boot:run` |
| `spring-boot4-samples-cas-server` | 8084 | **三期:真实 Apereo CAS 8.0.3 服务端**(官方 webapp overlay + Boot repackage):JSON 服务注册表、JDBC(H2,BCrypt)认证源、JPA 持久化票据、TGC/webflow 密钥外置 | `java -jar spring-boot4-samples-cas-server/target/*.war`(先 `clean package`) |
| `spring-boot4-samples-cas-client` | 8085 | **三期:CAS 客户端**(官方 spring-security-cas):ST 登录会话 + 属性释放展示 + 代理票据 PT 双链 + SLO 推送登出 | `./mvnw -f spring-boot4-samples-cas-client/pom.xml spring-boot:run` |
| `spring-boot4-samples-it` | — | 二期:**跨模块联调集成测试**(不产应用)。同一 JVM 真起 9000+8081/8082,跑通真实授权码(SSO)与 client_credentials 服务间调用全链路;三期追加 CAS 全链路测试(8084 探活条件启用) | `./mvnw -f spring-boot4-samples-it/pom.xml test` |

全部构建/测试(必须用自带 `./mvnw`,系统 Maven 会踩 protobuf 插件的 Guice bug):

```bash
./mvnw test                 # 全 reactor 五模块回归
./mvnw -f spring-boot4-samples-reactive/pom.xml test   # 单模块测试
```

## 安全相关模块联调(SSO 全链路)

凭证:本地用户与演示客户端 secret 一律 `Sb4Demo!2028`(生产请通过 `${SB4_SERVICE_CLIENT_SECRET:...}` 覆盖)。

1. 先起授权服务器(9000):

   ```bash
   ./mvnw -f spring-boot4-samples-oauth2-server/pom.xml spring-boot:run
   ```

   验证元数据:`curl http://localhost:9000/.well-known/openid-configuration`

2. 双模式登录(8081):访问 <http://localhost:8081/login>,默认登录页同时有
   本地表单(admin / `Sb4Demo!2028`,NoSSO 路线)与 SSO 入口(跳 9000 用 demo-web 客户端做授权码+PKCE,SSO 路线)。

3. JWT 资源服务器(8082):需在 9000 在场时启动,
   `curl http://localhost:8082/api/self` 会以 client_credentials 客户端(demo-service)
   向 9000 取 JWT 再回来自我展示,形成完整的服务间调用闭环:
   授权服务器签发 → 资源服务器验签 → 内建拦截器反向外呼。
   这两条真实链路同样由 `spring-boot4-samples-it` 模块自动化覆盖,`./mvnw test` 即可复跑。

4. 响应式栈(8083)独立运行:

   ```bash
   curl http://localhost:8083/reactive/products
   curl -X POST http://localhost:8083/reactive/products -H 'Content-Type: application/json' -d '{"name":"鼠标"}'
   # WebSocket:ws://localhost:8083/reactive/ws,发任意文本得大写回显 + 每秒 tick 推流
   ```

## CAS SSO 全链路联调(三期,8084 + 8085)

真实 CAS(不是自实现):apereo CAS 8.0.3 overlay war + 官方 spring-security-cas 7.1.2。

> ⚠️ CAS 8.0.3 官方构件是 **Java 25** 字节码:启动服务端需要 JDK 25
> (日常 `./mvnw test` 用的工程 JDK 21 不受影响,仅服务端运行时要求 25)。

```bash
# 1) 构建 & 启 CAS 服务端(8084,首次会拉取 ~122MB war)
./mvnw -f spring-boot4-samples-cas-server/pom.xml clean package
JAVA_HOME=<jdk25-home> java -Xmx1g -jar spring-boot4-samples-cas-server/target/*.war &

# 2) 启 CAS 客户端(8085;JVM 必须信任 CAS 自签库,否则验 ST 时 PKIX 500)
./mvnw -q -f spring-boot4-samples-cas-client/pom.xml package -DskipTests
JAVA_HOME=<jdk25-home> java \
  -Djavax.net.ssl.trustStore=spring-boot4-samples-cas-server/security/cas.p12 \
  -Djavax.net.ssl.trustStorePassword=BPZSNiLkwEZnzro \
  -Djavax.net.ssl.trustStoreType=PKCS12 \
  -jar spring-boot4-samples-cas-client/target/spring-boot4-samples-cas-client-1.0.0-SNAPSHOT-exec.jar &

# 3) 浏览器访问 → 跳 CAS 登录页(casdemo 或 employee,密码 Sb4Demo!2028)→ 回到首页
open http://localhost:8085/
#    首页:CAS 断言属性(displayName / email) + "调用下游服务"按钮(PT 演示)
#    POST /pt-call 用 PGT 申请 PT 再出站调 /proxy-api/echo(代理票据链闭环)
#    "退出登录"本地登出后跳 8084/cas/logout 完成 SSO 登出
```

自动化联调:`./mvnw -f spring-boot4-samples-it/pom.xml test` 中的
`CasFullFlowIntegrationTest` 会起 8085 并真实走"登录 ST 验证 → 8085 会话与
属性释放 → PT 申请与校验 → SSO 复用(免登录二次跳)→ SLO 推送摧毁本地会话"
七跳,以及 REST 票据 API + REST 认证源联合流程;**CAS(8084)不在场时整类自动跳过**,
日常 `./mvnw test` 回归零影响。

CAS 同时支持两种 REST 能力(配置与踩坑见 `spring-boot4-samples-cas-server/README.md`):
- REST 票据 API:`POST /cas/v1/tickets` 换 TGT → 换 ST → `/p3/serviceValidate`,
  支持 `DELETE /v1/tickets/{TGT}` 与 `POST /cas/v1/users`;
- REST 认证源:`cas.authn.rest[0]` 回调外部用户服务(Basic Auth + CAS Principal JSON),
  演示由 cas-client(8085)的 `/rest-auth/users/authenticate` 提供 `restdemo` 账号。

手工/演示联调用 Postman 集合(浏览器七跳 + 协议端点直验 + REST1~REST11):
`postman/cas-sso.postman_collection.json`,说明见 `postman/README.md`。
集合内 `execution`、`st`、`clientCsrf`、`pt` 与 REST 的 TGT/ST 均由前序请求 Tests
自动回填,无需手动复制;可用 Collection Runner 按顺序整体运行。

生产化提示:两模块的全部密钥/拓扑都有环境变量出口(见各模块 README);
演示密钥 `Sb4Demo!2028` 与内嵌 CAS 密钥**仅限本仓库联调,严禁沿用**。

## 关键坐标事实(Boot 4 模块化之后)

- OAuth2 相关 starter **改名**:`spring-boot-starter-security-oauth2-{authorization-server,client,resource-server}`(另有 `*-test` 变体);web/wb 测试 starter 拆分(`spring-boot-starter-webmvc-test`、`spring-boot-starter-webflux-test` 等)。
- Spring Authorization Server 已并入 Spring Security 7(`spring-security-oauth2-authorization-server`,版本同 Spring Security 7.1.2),由 Boot 自动装配,无需引入第三方。
- `ClientAuthenticationMethod` / `AuthorizationGrantType` 常量类移到了 `org.springframework.security.oauth2.core`;`ProviderDetails.getUserNameAttributeName()` 挪进 `getUserInfoEndpoint()`。
- Boot 4 无专门的响应式 WebSocket 自动配置模块,reactor-netty 的握手升级由 spring-webflux 直接感知,用框架标准三件套注册即可:`WebSocketHandler` + `SimpleUrlHandlerMapping(order=-2)` + `WebSocketHandlerAdapter`。
- yaml 里的 client-secret 需带编码前缀(如 `{noop}`),否则 `DelegatingPasswordEncoder` 解析失败、授权码流程 302 迷惑报错。

## 设计文档

多模块拆分与四个生产实践模块的设计决策见 `docs/plans/2026-10-31-multi-module-security-reactive-design.md`。
