# 多模块改造:生产实践(登录/OAuth2)+ 响应式栈 设计文档

日期:2026-10-31
状态:已确认(用户逐节确认后实施)

## 目标

把现有单模块工程改造为多模块 Maven 工程:
原 22 项特性示例原样搬入 core 模块;新增五个模块演示生产真实场景——
SSO/NoSSO 双模式登录、内嵌 OAuth2 授权服务器(签发 JWT)、JWT Resource Server、
以及 WebFlux + R2DBC + WebSocket 三合一的响应式栈。

## 模块拓扑

```text
spring-boot4-samples/                     # 根:父 POM(packaging=pom),mvnw 留在根
├── spring-boot4-samples-core/            # 原 22 项特性整体搬入(代码零修改)
├── spring-boot4-samples-login/           # formLogin(NoSSO)+ oauth2Login(SSO)双模式并存
├── spring-boot4-samples-oauth2-server/   # 内嵌 Spring Authorization Server(端口 9000)
├── spring-boot4-samples-oauth2-resource/ # JWT Resource Server + client_credentials 自调用
├── spring-boot4-samples-reactive/        # WebFlux + R2DBC(H2)+ WebSocket(端口 8083)
└── spring-boot4-samples-it/              # 二期可选:跨模块 e2e
```

- 根 pom 继承 `spring-boot-starter-parent` 4.1.2;子模块 parent 指向根,BOM/插件管理不变
- 固定端口约定:core=8080,oauth2-server=9000,login=8081,resource=8082,reactive=8083
- 统一根命令构建:`./mvnw test`;单模块运行:`./mvnw -pl <module> spring-boot:run`

## 安全模块设计

### oauth2-server(9000)
- 依赖 `spring-boot-starter-oauth2-authorization-server`(版本由 Boot BOM 管理)
- 内存 RSA JWK 签发 JWT;两个注册客户端:
  - `demo-web`:授权码流程,redirect_uri 指向 login 模块的回调
  - `demo-service`:client_credentials,供 resource 模块服务间调用
- 端点:`POST /oauth2/token`、`GET /.well-known/openid-configuration`

### login(8081)—— 两种登录形态并存
- 依赖 `starter-webmvc` + `starter-oauth2-client` + `starter-thymeleaf`
- 一条 SecurityFilterChain 同时 `formLogin()`(本地 InMemory 用户 + BCrypt,即 NoSSO)
  与 `oauth2Login()`(SSO,issuer 指向 9000);首页双入口,登录页显示两种登录方式
- 自测:表单登录走 MockMvc/form auth;SSO 真链路留给 it 模块

### oauth2-resource(8082)
- 依赖 `starter-oauth2-resource-server`;`oauth2ResourceServer().jwt()`,
  `/api/**` 需合法 JWT,`api.read` scope 可读
- 内置 configured `RestClient`(client_credentials 自动取 token)演示服务间调用
- **离线测试策略(确定性)**:测试不依赖 9000 端口——test 固件生成 RSA 密钥对,
  私钥签测试 JWT、公钥配置 NimbusJwtDecoder,只验证过滤器链/authority 映射/401-403

### it(二期可选)
- test 依赖三个安全模块;固定端口起 oauth2-server + 随机端口起 login/resource,
  真跑授权码跳转与 client_credentials 全链路

## reactive 模块(8083)
- 依赖 `starter-webflux` + `starter-data-r2dbc` + `io.r2dbc:r2dbc-h2`(BOM 管理)
- R2DBC:`ReactiveCrudRepository` + H2 内存库 + schema 初始化,`GET/POST /reactive/products`
- WebFlux:注解式 + 函数式 `RouterFunction` 并用,全链路不 `.block()`
- WebSocket:响应式 `WebSocketHandler`,端点 `/reactive/ws`(echo + 定时推流);
  Boot 4 模块化后 reactive WebSocket 自动配置归属以 jar 元数据核实
- 不引 Security(该模块纯粹讲响应式栈);测试 RANDOM_PORT + WebTestClient

## 迁移与构建约定
1. 新建根 pom(packaging=pom、modules、继承 starter-parent)
2. 现 `src/`、`pom.xml` 的 build 配置、旧 README 移入 core(包名/代码/测试零改动)
3. 根 README 改索引页(模块 | 端口 | 演示内容),core README 保留 1~22 章节
4. 先 core 回归全绿,再逐个落地新模块,最后 `./mvnw test` 全模块回归
5. 新模块不带 core 的 grpc/artemis 测试排除项(它们没有那些依赖)
6. 全程使用 `./mvnw`(Maven Wrapper 3.9.11,规避系统 Maven 3.9.12 的
   protobuf 插件 Guice 注入 bug;该插件只归属 core 模块)

---

## 实施记录(2026-11-01 完成)

全 reactor `./mvnw test` 回归通过,总耗时约 28s:

| 模块 | 测试数 | 覆盖点 |
|---|---|---|
| core | 21 | 原 22 特性示例整体回归(零代码改动,仅挪目录) |
| oauth2-server | 4 | well-known 元数据、匿名 401、client_credentials 签 JWT、错误 secret 401 |
| login | 4 | 默认登录页双入口、CSRF 全流程表单登录→首页 NoSSO 标记、Oidc 客户端注册 wiring |
| oauth2-resource | 5 | 过滤链 401/403/scope 与 claims、client_credentials 拦截器自调用 `/api/self` 全闭环 |
| reactive | 3 | R2DBC 种子读取、POST→GET→404、JDK WebSocket echo/tick |
| **合计** | **37** | |

落地中修正的设计假设(记录给后续踩坑者):

1. **reactive 测试客户端**:RestTestClient 绑定的是 Servlet `WebApplicationContext`,
   WebFlux 应用必须用 `WebTestClient`(webflux-test starter 已带依赖,
   需显式 `@AutoConfigureWebTestClient`,注解位于 `org.springframework.boot.webtestclient.autoconfigure`)。
2. **端口注入**:`@LocalServerPort`(`org.springframework.boot.test.web.server`)
   对 reactive RANDOM_PORT 同样生效;`WebServerApplicationContext` 包路径迁移到了
   `org.springframework.boot.web.server.context`。
3. **H2 标识符大小写**:Spring Data 4 生成的 SQL 对表/列名带引号且列名转大写、
   表名保留原样,修法是 r2dbc URL 追加 `;CASE_INSENSITIVE_IDENTIFIERS=TRUE`
   + schema.sql 用带引号小写建表。
4. **H2 内存库跨测试存活**:`DB_CLOSE_DELAY=-1` 使行数据在同一 JVM 的测试间共享,
   断言种子数据要写"存在性"而非固定行数(或每测试清库)。
5. 登录成功后的 Location 是**绝对 URL**(默认处理器拼本地端口),断言不能约定相对路径。

---

## 二期实施记录(2026-11-01 完成)

新增模块 `spring-boot4-samples-it`:跨模块真实联调(SOA 前置条件:三个应用模块的
spring-boot-maven-plugin 配 `classifier=exec`,保留普通 jar 作主构件供 it 依赖)。

### 测试矩阵(it 模块 7 个测试,全绿)

- `SsoAuthorizationCodeFlowIntegrationTest`(2):
  - AS 的 OIDC discovery 文档;
  - 授权码+PKCE 的 SSO 全链路:8081 SSO 入口 → 9000/authorize 未登录 → AS 匿名登录页
    → 表单(ituser/CSRF)→ 重放 authorize → 发码回 8081 回调 → 首页标注"SSO(OIDC 授权码)"。
  - 手写"浏览器替身":JDK HttpClient + 关闭自动重定向 + 按 host:port 隔离的 JSESSIONID jar。
  - JWT 资源验签等价普适(不上 it)。
- `ClientCredentialsServiceToServiceIntegrationTest`(5):
  token 端点签发 JWT、错误 secret 401、
  scope 授权矩阵(api.read 可读/写 403/api.write 才可写)、
  伪造 token 401、/api/self 自调用对真实 AS 闭环。

### 二期踩坑记录(给后来人)

1. **repackaged fat jar 阻塞跨模块依赖**:默认 spring-boot repackage 替换主构件,
   依赖方拿到的 jar 里类都在 BOOT-INF 下 → classloader 找不到。
   修法:各 app 模块给 plugin 配 `<classifier>exec</classifier>`,
   让普通 jar 留作主构件,fat jar 降级为 -exec.jar。
2. **同 JVM 上下文的 application.yml 冲突**:三个 app jar 都有同名 application.yml,
   SpringApplicationBuilder 用 `spring.config.location=optional:file:<兄弟模块 target/classes>`
   指向"模块真实发布的配置",顺带验证了打包产物。
3. **AS 的 formLogin 入口点只认 HTML**:SAS/Boot 的 exception hander 用
   MediaTypeRequestMatcher,HTTP 客户端必须声明 `Accept: text/html` 才会 302 到 /login,
   否则 authorize 未登录直接 401(浏览器天然满足,API 客户端不满足)。
4. **共享 classpath + WelcomePageHandlerMapping 陷阱**:it 的 JVM classpath 上有
   login 模块的 `templates/index.html`,AS 上下文因此把 `/` 注册成欢迎页
   (Boot 日志 `Adding welcome page template: index`),换出与 AS 无关的 index 页。
   it 测试中登录成功跳 `/` 时改"重放原始 authorize URL"(同一 state/PKCE 对
   login 应用会话依然自洽),绕开了欢迎页与 AS 默认链无 SavedRequest 的组合。
5. **OAuth2 客户端侧 secret 不带 {noop}**:resource 应用 yaml 原本写成
   `{noop}Sb4Demo!2028`,拦截器按字面把 `{noop}...` 发给 token 端点 → invalid_client。
   编码前缀只在授权服务器 registration 侧需要;客户端侧放解码后的明文
   (此前 stub 测试不校验 secret,没暴露)。
6. 资源模块的 `/api/self` 异常路径会经 /error 派发,其 401 外观掩盖根因 ——
   联调排障先看应用日志的 Controller 异常栈,再看 HTTP 状态。

### 根回归(now)

`./mvnw test` 全 reactor:六个模块全绿(core 21 + oauth2-server 4 + login 4 +
oauth2-resource 5 + reactive 3 + it 7 = **44 tests**)。
