# spring-boot4-samples-cas-client

生产实践:**官方 spring-security-cas(Security 7)接入真实 CAS 8**,端口 **8085**。
一条安全配置手写两条链,不依赖 Boot CAS DSL:

- **链 A(浏览器)**:`CasAuthenticationEntryPoint` 跳 8084 登录 → `CasAuthenticationFilter`
  收 ST 验证(`/p3/serviceValidate`)并代言 PGT 回调 `/callback.pgt` → 建立会话,首页展示
  CAS 释放的属性(displayName / email 等)。
- **链 B(服务间)**:`/proxy-api/**` 只认代理票据 PT。入口 `POST /pt-call` 以
  `AttributePrincipal.getProxyTicketFor(...)`(持 PGT)向 CAS 申请 PT 后出站调用同链
  受保护端点,演示"代理链"闭环;`/p3/proxyValidate` 校验、无会话、401 JSON。
- **REST 用户服务(供 CAS REST 认证源调用)**:`POST /rest-auth/users/authenticate` 走浏览器链但
  放行且免 CSRF,控制器 `RestAuthUserController` 用 Basic Auth 校验 `restdemo`
  (账号/邮箱/手机号)并返回 CAS `SimplePrincipal` JSON(带 `@class`/`attributes` 多态类型标识),
  供 cas-server 的 `cas.authn.rest[0]` 联调;生产换成真实用户服务即可。

## 启动与联调(演示拓扑)

```bash
# 1) CAS 服务端(8084)在场 → 构建并起客户端
#    注意:客户端 JVM 必须信任 CAS 自签证书库 cas.p12,否则验 ST/PGT 回调时
#    PKIX path building failed(表现为 /login/cas 500)
./mvnw -f spring-boot4-samples-cas-client/pom.xml package -DskipTests
JAVA_HOME=<jdk25-home> java \
  -Djavax.net.ssl.trustStore=../spring-boot4-samples-cas-server/security/cas.p12 \
  -Djavax.net.ssl.trustStorePassword=BPZSNiLkwEZnzro \
  -Djavax.net.ssl.trustStoreType=PKCS12 \
  -jar target/spring-boot4-samples-cas-client-1.0.0-SNAPSHOT-exec.jar &

# 2) 浏览器匿名访问 → 自动跳 CAS 登录(casdemo / Sb4Demo!2028)
open http://localhost:8085/
```

环境变量(`application.yml` 中 `demo.cas.*`,生产必改):

| 键 | 默认 | 语义 |
|---|---|---|
| `CAS_DEMO_CAS_PREFIX` | `https://localhost:8084/cas` | CAS 服务端协议前缀(HTTPS 自签) |
| `CAS_DEMO_CAS_LOGOUT` | `https://localhost:8084/cas/logout` | 本地登出成功后的 CAS 登出页 |
| `CAS_DEMO_APP_BASE_URL` | `http://localhost:8085` | 本应用对外地址(确定 service/回调) |

## 装配关键点(踩坑实录,均有源码注释对照)

1. **单点登出过滤器必须走容器层**:`SingleSignOutFilter`(cas-client-core 4.x)靠 `init(FilterConfig)`
   初始化静态 handler,进 `SecurityFilterChain` 不会触发;用 `FilterRegistrationBean(order=-110)`
   注册在安全链更前,另配 `SingleSignOutHttpSessionListener`。
2. **链顺序**:Spring Security 7 不再对 `SecurityFilterChain` 排序(`@Order` 无效,Bean 声明顺序也
   不保证)——兜底链直接用 `RequestMatchers.not(proxy 路径)` 排除后归属,顺序无关才稳。
3. **错误 dispatch 掩盖**:`/proxy-api` 的 401 若用 `sendError`,容器转 `/error` 会被兜底链
   接住变成 302 跳登录;入口点直接写 JSON 401,并在浏览器链放行 `/error`。
4. **属性读取位置**:cas-client 4.1.1 的 `assertion.getAttributes()` 恒为空 map,释放属性在
   `assertion.getPrincipal().getAttributes()`(AttributePrincipal)上。
5. **PT 的 service 契约**:申请与校验的 `targetService` 字符串必须逐字符一致
   (`http://localhost:8085/proxy-api/echo`,由 `CasAuthenticationDetailsSource` 从请求推导)。
6. **双链独立 key**:两把 provider key 防跨链伪造;`statelessTicketCache` 显式置
   `NullStatelessTicketCache`。
7. **PT 兑换端点是 `/proxy` 不是 `/p3/proxy`**(实施修错实录):CAS 8 里 PGT→PT 的
   兑换由 v2 `ProxyController` 承接(`GetMapping path="/proxy"`,且官方 Security 忽略
   清单里也只放行 `/proxy`);`/p3` 下只有 `proxyValidate`。`Cas20ProxyRetriever` 的
   前缀必须是 `serverUrlPrefix` 本身(它会自己拼 `/proxy`);早期按"与 Cas30 家族
   对齐"传 `prefix+"/p3"` 打到不存在的 `/p3/proxy`,PT 申请一律 404/403。
8. **PT 校验必须白名单自身代理链**(实施实录,症状是 `/pt-call` 里出站 401:PT 在
   CAS 侧 `SERVICE_TICKET_VALIDATE_SUCCESS`,本端却拒):`Cas30ProxyTicketValidator`
   校验应答必含 `cas:proxies`(代理链,最外层即本应用自己的 PGT 回调 URL),而
   cas-client 默认 `allowedProxyChains` 为空 = `No proxy chain matched` 一律拒。
   正解:`setAllowedProxyChains(new ProxyList(List.of(new String[]{pgtCallbackUrl})))`
   精确只信自己一层(服务端注册表 `proxyPolicy` 已把可代理目标限死 8085,双保险)。
9. **模板名是跨模块全局命名空间**:it 联调时两模块同 JVM(surefire 扁平
   classpath),本模块 `templates/index.html` 与 login 模块同名会被
   Thymeleaf 按 classpath 顺序抢先解析 → 改名 `templates/cas-home.html`
   (生产多 jar 同容器部署同理,资源名全局唯一)。
10. **浏览器链登出 CSRF 自愈**(实施实录,症状是"退出登录"弹 Whitelabel 403):
    浏览器停留的旧页面(应用重启/会话过期/前进后退)表单里的 `_csrf` 与当前
    会话对不上,`POST /logout` CSRF 校验失败走 `AccessDeniedHandler` → 死路 403。
    正解:浏览器链 `exceptionHandling.accessDeniedHandler` 对该类拒绝
    `sendRedirect("/")` —— 匿名则入口点顺路送去 CAS 登录,已登录则首页重新
    渲染出新 `_csrf`,用户重提即可;其它真·越权仍 403,不影响收紧语义。
    链 B(`/proxy-api/**`)CSRF 本就 disable,无需同样处理。
11. **REST 用户服务端点(供 CAS REST 认证源调用,实施实录)**:
    - `/rest-auth/**` 属浏览器链覆盖范围,必须 `permitAll()` 且对 POST 豁免 CSRF,
      否则 CAS 的 Basic Auth 回调会拿到 302/403(表现为 CAS 日志 REST 认证失败);
    - 控制器自行解析 `Authorization: Basic`,不依赖会话/Cookie;密码只存 BCrypt 哈希
      (从 `accounts.sql` 复制哈希时曾错 1 个字符导致 REST 源一律 401,务必用真实密码比对验证);
    - 响应 `SimplePrincipal` JSON 需按 CAS 默认多态类型写 `@class`、`attributes` 的
      `@class:java.util.LinkedHashMap` 及 List 值 `["java.util.ArrayList",["值"]]` 包装;
    - 可执行 jar 是 `target/*-exec.jar`(普通 `*-SNAPSHOT.jar` 无主清单)。
12. **Postman 自动化串联所需的两个实测点**:
    - 启动客户端的 JVM 必须信任服务端自签证书(`-Djavax.net.ssl.trustStore=.../cas.p12`),
      否则浏览器跳3 `/login/cas` 500 `PKIX path building failed`;
    - `/pt-call` 页面文字仍脱敏展示 PT 前缀,但 `data-pt` 属性带完整 PT(仅供演示联调
      Postman 自动提取,生产勿暴露票据);PT 一次性,跳5 内部已用它调用 `/proxy-api/echo`。

## 测试

- `CasClientSecurityFlowTest`(RANDOM_PORT,离线):入口 302 + service 编码、/proxy-api 401、/pt-call 匿名 403。
- `CasClientWiringTest`(MOCK):双 `ServiceProperties`、共享 PGT 存储、SLO 容器注册、ورoles 属性映射。
- 真链路(ST/属性/PT/SLO 推送):`spring-boot4-samples-it` 的 `CasFullFlowIntegrationTest`,
  探测 8084 在场才跑。
