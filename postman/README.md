# CAS SSO 联调用 Postman 集合

`cas-sso.postman_collection.json` —— 真实 CAS 8(8084)+ 官方 spring-security-cas 客户端(8085)的
手工/演示联调脚本,语义等价于 `spring-boot4-samples-it` 的 `CasFullFlowIntegrationTest`(七跳),
并新增「③ RESTful 认证」文件夹覆盖 REST 票据 API 与 REST 认证源。

## 用法

1. **前置**:两服务在场(按下方顺序;cas-client 的 JVM 必须信任 CAS 自签证书,否则跳3 报 500 `PKIX path building failed`)——
   ```bash
   JAVA_HOME=<jdk25-home> java -Xmx1g -jar spring-boot4-samples-cas-server/target/*.war &   # 8084,JDK 25
   JAVA_HOME=<jdk25-home> java \
     -Djavax.net.ssl.trustStore=spring-boot4-samples-cas-server/security/cas.p12 \
     -Djavax.net.ssl.trustStorePassword=BPZSNiLkwEZnzro \
     -Djavax.net.ssl.trustStoreType=PKCS12 \
     -jar spring-boot4-samples-cas-client/target/spring-boot4-samples-cas-client-1.0.0-SNAPSHOT-exec.jar & # 8085
   curl -sk -o /dev/null -w '%{http_code}\n' https://localhost:8084/cas/login  # → 200(自签用 -k)
   ```
2. 变量说明(两种导入方式都可用):
   - 集合里已内嵌 **Collection Variables**(集合 → Variables 页签):`casBase`、`clientBase`、
     `service`、`targetService`、`username`(casdemo)、`restUsername`(restdemo)、
     `password`(`Sb4Demo!2028`,演示密语仅限本仓联调),以及运行时自动回填的
     `execution`/`st`/`clientCsrf`/`pt` 与 `rest*`;不建 Environment 也能直接跑。
   - 如需 **Postman Environment**,导入 `postman/cas-sso.postman_environment.json`
     (环境名「CAS SSO 本地联调」),右上角选中该环境即可覆盖上述静态基础变量。
     注意:运行态票据变量(execution/st/clientCsrf/pt/rest*)故意只放在集合变量里由 Tests 回填,
     不写进 Environment(环境变量优先级高于集合变量,写空值会反过来覆盖回填值)。
   - 集合内所有请求的 URL(host/path/query)全部由变量驱动,不含硬编码 `localhost:8084`/`8085`;
     打开请求应看到 `{{casBase}}/login...`、`{{clientBase}}/...`,改环境变量即可切换目标地址。
3. 在 Postman 里 **按顺序** 执行(逐个 Send 或用 Collection Runner 整体跑;**无需手动复制任何 ST/PT/PGT**):
   - **「① 浏览器七跳」**:Tests 自动提取/回填 `execution`、`st`、`clientCsrf`、`pt` 并断言每跳语义;
  若跳2 提示 200 仍在登录页:通常是 execution 失效(重跑跳1)或重定向被自动跟随消费了 ST(本集合已用
  `protocolProfileBehavior.followRedirects=false` 关闭跳2/跳6 的自动跟随;仍异常时确认 Postman 请求
  Settings 里 "Automatically follow redirects" 为关闭);
   - **「② 协议端点直验」**:直接使用自动回填的 `st`/`pt` 变量;ST/PT 均一次性(跳3/跳5 已消费),
     因此直验返回 failure 报文属预期,断言按双态处理;
   - **「③ RESTful 认证」**(REST1~REST11):REST 无需 Cookie/CSRF,自动回填
     `restTgtUrl`/`restSt`/`restAuthTgtUrl`/`restAuthSt`。REST1~5 用 `casdemo`(JDBC),
     REST6 起用 `restdemo`(REST 认证源,需 8085 的 `/rest-auth/users/authenticate` 在场)。
   Cookie(Cookie 罐)自动管理:8084 的 TGC(path `/cas/`)与 8085 的 JSESSIONID 各归各处;
   REST 请求使用独立变量,不会复用浏览器 TGC。

## 集合内嵌的踩坑事实(与实施实录一致,勿"顺手优化")

| 事实 | 原因 |
|---|---|
| 跳2/跳6 关闭"自动跟随重定向" | ST 只能用一次:跟随就会由会话建联消费掉(表现为跳2 断言拿到 200、无 Location,跳3 用空 `st` 打 `/login/cas` 得 401 JSON);必须在 item 层写 `protocolProfileBehavior.followRedirects=false`,Postman 不识别 `request.followRedirects` 字段 |
| 跳1 必须回填 webflow `execution` | 每张登录页的值都变,复用旧值 = 回登录页(200) |
| `/pt-call`、本地 `/logout` 要带 `_csrf` | 8085 浏览器链 CSRF 开启(值来自跳3/跳4 首页表单) |
| PT 兑换 = `{{casBase}}/proxy` | `/p3` 下无 proxy 端点(v2 ProxyController 承接,官方 Security 忽略清单也只有 `/proxy`);PGT 只在 8085 内存,不落浏览器,故集合不提供手工 `/proxy` 请求,真实兑换在跳5内完成 |
| 跳5 自动提取 PT | 页面可见文字仍脱敏展示前缀,完整 PT 只输出在 `data-pt` 属性(演示联调用途,生产勿暴露),Tests 自动回填变量 `pt` |
| `p3/serviceValidate` / `p3/proxyValidate` 的双态断言 | ST/PT 均一次性且会过期(且跳3/跳5 已消费),直验失败属预期,断言校验协议报文并打印而非硬故障 |
| 403 → 302 回 `/` 的自愈 | 用失效/过期的 `_csrf` 提交 `/logout`(或 `/pt-call`)不再 Whitelabel 403:浏览器链 `AccessDeniedHandler` 重定向 `/`,首页会带出新 `_csrf` 供重放(若脚本见到 302,重取首页 `_csrf` 再发一次即可) |
| 跳7 登出后最终是 CAS 登录页,不是「注销成功」页 | 服务端配置 `cas.logout.redirect-url=${cas.server.prefix}/login`:`GET /cas/logout` 清 TGC/TGT 后先 302,Postman 自动跟随落到 `/cas/login`(200);断言应为 200 + 登录页表单 `name="execution"` + `TGC` Cookie 已清空 |
| cas-client 启动 JVM 必须信任 `cas.p12` | 客户端验 ST/PGT 回调走 `https://localhost:8084`,不信任自签证书会 `PKIX path building failed`(跳3 500);启动加 `-Djavax.net.ssl.trustStore=...cas.p12` 等参数 |
| REST 换 TGT 要带 `Accept: text/plain` | 默认 `*/*` 或 `text/html` 时 CAS 返回 HTML 的 "TGT Created" 页,TGT id 在 `Location` 头;`text/plain` 时响应体直接是 TGT id |
| REST 换 ST:响应体即 ST | POST `/v1/tickets/{TGT}` 表单 `service` 必须命中服务注册表;ST 一次性,REST3/REST8 需紧跟 REST2/REST7 |
| DELETE / 状态查询不要带 `Accept: text/plain` | `DELETE /v1/tickets/{TGT}` 与状态查询 `produces=application/json`,带 `text/plain` 会 406;Postman 默认 `*/*` 或 `application/json` |
| REST 认证源账号 `restdemo` 需 8085 在场 | `restdemo` 不在 H2(JDBC),CAS 通过 `cas.authn.rest[0]` 回调 8085 的 `/rest-auth/users/authenticate`;错误凭据整体 401 |
| REST 认证源响应 JSON 的 `@class` 不能省 | CAS Jackson 默认多态:`attributes` 要 `"@class":"java.util.LinkedHashMap"`,List 值要包成 `["java.util.ArrayList",["值"]]`(详见 cas-server README 的 REST 踩坑实录) |
| 多认证源回退失败记录不能进 JPA 票据 | 成功认证保留前面处理器 failures,JPA 序列化 TGT 会超 `VARCHAR(32000)` 或异常 cause 自引用 500;由 `RestSupportConfig` 的 MixIn 忽略 `failures` 解决 |

## 与 it 测试的关系

- 集合针对**人在场**的联调/验收,7 跳与 REST 请求按序执行(变量自动串联);
- CI 用 `./mvnw -f spring-boot4-samples-it/pom.xml test`(`CasFullFlowIntegrationTest`,
  含 `restfulTicketApiAndRestAuthenticationSourceFlow`;8084 不在场整类自动跳过,日常 reactor 回归零影响);
- 浏览端 SLO(登出推送摧毁 8085 会话)在 Postman 里不可见 —— 推送发生在 CAS
  back-channel(观察 8084 日志 `[1] logout requests were processed`),会话摧毁由 it 第七跳证明。
