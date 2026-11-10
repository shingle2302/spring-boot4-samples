# CAS SSO 生产级模块设计(cas-server + cas-client)

日期:2026-11-01。二期(多模块 + 联调)完成后的三期工作。
读者约定:与仓库既有模块阅读风格一致(中文注释、独立测试、README 集中在根索引)。

## 已确认的决策(用户拍板)

1. **双模块**:CAS 协议服务端 + Spring Security 官方 CAS 客户端,延续 oauth2-server/login 的"服务端+客户端+it 联调"三件套形态。
2. **服务端用真实 Apereo CAS 8**,不用自实现:用户指明"CAS 8 是 Spring Boot 4"。核实:cas-server-webapp 8.0.x 已 GA(8.0.3,2026-10 保养版),Boot 4 基线成立;8.1-RC 起要求 JDK 25,本机 JDK 21 → 锁 **8.0.3**。官方构件在 Maven Central(Maven overlay 可行,不必 Gradle)。
3. **分层回归**:reactor 日常 `./mvnw test` 不起 CAS(war 116MB、启动 20~40s);真实链路测试放 it 模块,**运行期探测 8084 端口存活才启用**,否则自动跳过。
4. **生产级深度**:JSON 服务注册表 + JDBC 认证源(H2,BCrypt)+ JDBC 票据持久化(H2)+ TGC crypto 密钥必配(环境变量可用)。
5. **客户端特性集**:CasAuthenticationProvider(ST 验证 + PGT 回调)+ 属性释放展示 + SingleSignOutFilter/Listener(CAS 推送的登出)+ 代理票据 PT(双安全链:链 A 浏览器身份,链 B /proxy-api/** 只验代理票据)。

## 拓扑与端口

| 模块 | 端口 | 形态 |
|---|---|---|
| spring-boot4-samples-cas-server | 8084 | packaging=war,maven-war-plugin overlay `org.apereo.cas:cas-server-webapp:8.0.3`,产出可 exec war,`java -jar` 启动 |
| spring-boot4-samples-cas-client | 8085 | 普通 Boot 4 模块,依赖 spring-security-cas |
| spring-boot4-samples-it | — | 追加 CasFullFlowIntegrationTest(@EnabledIfPortOpen 8084) |

## cas-server 模块

- pom:本地源自码 java 零文件;依赖(groovy:none)——
  `cas-server-support-json-service-registry`、`cas-server-support-jdbc-ticket-registry`、`cas-server-support-jdbc-authentication`、`com.h2database:h2`;overlay 依赖 `cas-server-webapp:8.0.3 (war)`。
- overlay 资源(src/main/webapp/WEB-INF/classes/,合并时覆盖 webapp):
  - `application.properties`:server.port、`cas.server.name=http://localhost:8084`、
    `cas.service-registry.json.location=classpath:/services`、
    `cas.tgc.crypto.*`(演示默认 + `${ENV:default}` 覆盖)、
    `cas.authn.jdbc.query[0].*`(H2 accounts 表,BCrypt,employee_id/pwd_hash)、
    `cas.ticket.registry.jdbc.*`、连接 URL 用 H2 `INIT=RUNSCRIPT` 幂等建库。
  - `services/*.json`:cas-client 8085 注册(serviceId 正则、属性全量释放、proxy 策略允许本仓库演示链)。
  - `schema.sql`/`data.sql`:accounts(customer/employee)种子账号(casdemo / Sb4Demo!2028 BCrypt)。
- 构建:`./mvnw -f spring-boot4-samples-cas-server/pom.xml package` → target/*.war(exec);
  启动:`java -Xmx1g -jar target/*.war`(首次构建需网速耐性)。

## cas-client 模块

- 安全(Security 7):链 A `/`:`CasAuthenticationEntryPoint`+`CasAuthenticationFilter`
  (Cas20ServiceTicketValidator + PGT 回调 `/callback.pgt`);链 B `/proxy-api/**`:
  `Cas20ProxyReceivingTicketValidator` 只验代理票据。
- 页面(thymeleaf):index = 身份、SSO 标记、CAS 释放的属性表、"调用下游(PT)"按钮;登出走 CAS `/cas/logout`。
- SLO:SingleSignOutFilter + SingleSignOutHttpSessionListener,接 CAS /logout 的宣推 XML。
- 配置 application.yml:CAS base/prefix、service URL、pgtUrl;可 `${ENV:default}`。

## it 模块(条件启用)

`@EnabledIfPortOpen("8084")` — TCP 探活;未启动 → 测试跳过(surefire 输出 skipped)。
链路:8085 未登录 → CAS 登录页(webflow execution 字段)→ 提交账号 → 302 回 service 带 ticket →
client 验证建立会话 → 首页显示 SSO + 属性 → PT 链:主页面调 /proxy-api(带 PT)→ 200 返回。

## 回归口径(分层)

- `./mvnw test`(root):六模块 + cas-client 离线测试全绿;it 模块 CAS 全链路 skipped。
- CAS 联调:`java -jar cas-server 模块 war`(8084)后再跑 it 模块或手工演示。

## 已知风险(实施期验证项)

1. cas-server-webapp central 构件是否 self-exec(Boot war)→ 据 MANIFEST 判定,不是则包 `cas-server-webapp-tomcat` 变体或 overlay 加 spring-boot 插件。
2. CAS 8.0.3 具体属性名(jdbc authn/ticket registry/service registry 的 key)以 war 内 bundled 文档 / @ConfigurationProperties 元数据为准,实施即校。
3. JSON 服务注册表模板的 @class 全限定名(CAS 7+ 有改名)。
4. PT/PgtValidation 链的 service 注册需要 proxy 计量策略,JSON 字段照实配。
5. 首次 Maven 下载 ~116MB war + 支持 jar,网络偶发 TLS 失败需 retry。

## 交付物与验收

- reactor 回归全绿(it CAS 部分 skipped),README 完成,设计文档保留本文 + 追加"实施记录"章节。
- 真实联调链路在本机跑通(CAS 8084 启动 → it 全链路绿 → SLO/PT 生效)。

## 实施记录(三期,2026-11-07 追加)

设计 → 实施的差异与定案(均已核实到字节码/配置元数据,非猜测):

1. **构件**:CAS 8 的 `cas-server-support-jdbc-ticket-registry` 不存在(6.x 遗名);
   持久化票据改 `cas-server-support-jpa-ticket-registry`(自带 hibernate/jpa-util/jdbc-drivers)。
   `spring-security-cas` 直接用 7.1.2(Security 7.1.2 坐标下无版本钉子问题,
   传递 `org.apereo.cas.client:cas-client-core:4.1.1`,包名已迁 `org.apereo.cas.client.*`)。
   **JDK 修正(实施撞上)**:CAS 8.0.3 官方构件即 **Java 25** 字节码(major 69,
   webapp-init 与 core-api 的 .class 头均核实),运行服务端需 JDK 25 ——
   早期"8.1-RC 起才要 25"的判断作废;日常 reactor 回归(编译/测试)仍可 JDK 21。
2. **BOM 防线**:cas-server 模块 `dependencyManagement` 先导入 `cas-server-support-bom:8.0.3`
   (管 945 构件),防 Boot 4.1.2 父 POM 与 war 内 4.1.0/7.0.x 基线撞版本。
3. **重打包**:central `cas-server-webapp:8.0.3` 是普通 war(MANIFEST 无 Main-Class);
   maven-war-plugin overlay(本模块 `src/main/webapp`)→ spring-boot 插件 repackage 成
   exec war,main 类 `org.apereo.cas.web.CasWebApplication`。
4. **类名/属性名**(8.0.3 核实):服务释放策略 `ReturnAllAttributeReleasePolicy`(单数!);
   JSON 注册表 `@class=org.apereo.cas.services.CasRegisteredService`,proxy 策略
   `RegexMatchingRegisteredServiceProxyPolicy`;`cas.http-client.allow-local-urls` 默认 true;
   TGC crypto 加密/签名 key 默认 512 字符,webflow 加密 key 16 字符(配置元数据 jar 抽验)。
5. **cas-client 4.1.1 要点**(反编译证实):
   - proxy-receiving validator 并入 `Cas20ServiceTicketValidator`/`Cas30ProxyTicketValidator`;
     `Cas30ServiceTicketValidator.setProxyCallbackUrl(/callback.pgt)` + `ProxyGrantingTicketStorageImpl`
     + `Cas20ProxyRetriever(prefix)`(**不拼 /p3**,见第 10 条:PT 兑换端点是 `${prefix}/proxy`)
     → URL 模板 `${prefix}/proxy?pgt=...&targetService=...`。
   - `CasAuthenticationFilter` + `ServiceProperties.setAuthenticateAllArtifacts(true)` → 链 B
     任意路径带 ticket 未认证即触发,token `CasServiceTicketAuthenticationToken.stateless`;
     校验 service 由 `ServiceAuthenticationDetailsSource` 从请求推导 —— PT 的 targetService
     必须与请求去参后逐字符一致(约定 `http://localhost:8085/proxy-api/echo`)。
   - **AuthenticationUserDetailsService 里 `assertion.getAttributes()` 恒为空 map**
     (单参 AssertionImpl 构造 attributes=emptyMap),释放属性在
     `assertion.getPrincipal().getAttributes()`(AttributePrincipal)。
   - SLO:`SingleSignOutFilter` 需容器调 `init(FilterConfig)`(静态 HANDLER)→
     必须 `FilterRegistrationBean(order=-110)`;`CasAuthenticationFilter` 不暴露为 Filter Bean。
6. **Security 7 手写装配的三个坑**(实施时撞上,均有 curl/TRACE 佐证):
   - 多 `SecurityFilterChain` **不再排序**:`@Order` 与 Bean 声明顺序都不可靠
     (Spring 反射方法序不保证)。兜底链用 `RequestMatchers.not(PathPattern("/proxy-api/**"))`
     显式排除,与链顺序解耦。
   - 链 B 401 若走 `sendError`,容器 error dispatch → `/error` 被兜底链接管 → 对外 302 跳 CAS
     (test 401 断言失败、curl 定位)。修复:入口点直接写 JSON 401 + 兜底链 `permit "/error"`。
   - `AntPathRequestMatcher/antMatcher` 已删除(Security 7),改 `PathPatternRequestMatcher`。
   - 装配两份 `ServiceProperties` 时注入需 `@Qualifier` 消除按类型歧义。
7. **入口点验收注**:Security 的 `CasAuthenticationEntryPoint.createServiceUrl` 经
   `WebUtils.constructServiceUrl`,service 参数整体 URL 编码(离线断言比对编码值)。
8. **服务端"干净启动"修复链**(2026-11-07/08 实录,6 个独立坑,逐个以启动日志定位):
   - central 的 `cas-server-webapp` 是"外部 Tomcat 部署"用的通用 war,**不含任何
     `ServletWebServerFactory`**(启动报 `MissingWebServerFactoryBeanException`)。
     exec war 正解 = 本模块补 `spring-boot-starter-tomcat`(Boot 父 POM 管 11.x)。
   - `CasCoreWebMessageSourceConfiguration` 与 Boot `MessageSourceAutoConfiguration`
     同名 bean 冲突 → overlay 固化 `spring.main.allow-bean-definition-overriding=true`。
   - 官方 webapp 捆 **12 个 Micrometer registry**(graphite/influx/atlas/otlp/ganglia/
     cloudwatch/datadog/newrelic/prometheus/elastic/statsd/jmx),Boot 见 jar 即启用导出
     自动配置并要求必配项(datadog 的 apiKey 等)→ 启动即失败。12 个
     `management.<backend>.metrics.export.enabled=false` 全部显式关闭。
   - Boot 4 `DataSourceHealthContributorAutoConfiguration` 断言失败:CAS 自建
     连接池不走标准注册路径,健康指示器集合为空 → `management.health.db.enabled=false`。
9. **JDBC 认证必须成对依赖**:`cas-server-support-jdbc-authentication` 只有 handler 实现;
   `@Query/@Bind/@Search` 等 `CasJdbc*AuthenticationConfiguration` 与
   `AutoConfiguration.imports` 在**无后缀**的 `cas-server-support-jdbc` 里。只引前者时
   启动完且无报错,但 `DefaultAuthenticationManager` 只看到 `ProxyAuthenticationHandler`。
   另:**属性映射分隔符是冒号**(`display_name:displayName,email:email`)——
   `CoreAuthenticationUtils.transformPrincipalAttributesListIntoMultiMap` 字节码证实
   `Splitter.on(":")`,老文档的 `->` 会被整串当列名($`display_name->displayName` 查无此列)。
10. **PT 兑换端点是 `/proxy`**(v2 `ProxyController`,`GetMapping path="/proxy"`)。
    `/p3` 下只有 `proxyValidate`;`/cas/p3/proxy` 无 Controller(404)。CAS 8 内置
    Security 忽略清单里也**只有 `/proxy`** 没有 `/p3/proxy`。客户端 `Cas20ProxyRetriever`
    传 `serverUrlPrefix`(不拼 /p3)后,PT 演示 `/pt-call` 即 200。
11. **SLO 永不推送的根因 = key 字节长度**(2026-11-08 定案,字节码 + jose4j 双证实):
    key 字符串进 `oct`-JWK 的 `k` 字段会被 **Base64 解码**;早期"512 个十六进制字符"
    解出 384 B = 3072 bit,而 A256CBC-HS512(HS512 签名同理)要求 **512 bit = 64 B**,
    报 `Invalid key for dir with A256CBC-HS512... 3072 bit provided` 后 CAS 退化为
    **每进程随机 key** → 现象三连:TGC kid 每次重启漂移、登出读 TGC 连抛
    `DecryptionException`(webflow key 16 个 hex 字符按 Base64 解 12 B ≠ 16 B,同病)→
    TGT 取不到 → `[1] logout requests were processed` 永不出现。
    正解:TGC 加密/签名 = Base64(random 64B)、webflow 加密 = Base64(random 16B)、
    webflow 签名 = Base64(random 64B)。修后:登出即回推 back-channel POST
    `logoutRequest` 到 service URL,i 七跳全绿,根 reactor 全量 test 全绿。
    (注:重启后旧 TGC 失效是预期 —— 票据注册表为 H2 内存库,TGT 本身不跨进程,非解密问题。)
12. **it 期模板撞名**:surefire(扁平 classpath)下 cas-client 的 `templates/index.html`
    与 login 模块同名,Thymeleaf 按 classpath 顺序取到别人家模板;改名
    `templates/cas-home.html` + `HomeController` 返回 `"cas-home"`(跨模块资源名
    全局命名空间,生产多 jar 部署同理)。
13. **链 B 校验 PT 必须白名单自身代理链**(2026-11-09 实录,浏览器/真实流程暴露):
    `/pt-call` 出站 401,但 CAS 侧 `SERVICE_TICKET_VALIDATE_SUCCESS` —— PT 校验应答
    含 `cas:proxies`(代理链=本应用自己的 PGT 回调 URL `/callback.pgt`),而
    cas-client `Cas30ProxyTicketValidator` 默认 `allowedProxyChains` 为空,
    `ProxyList.contains` 无匹配 → `InvalidProxyChainTicketValidationException` →
    链 B provider 抛凭据无效 → 401。正解:`setAllowedProxyChains(new ProxyList(
    List.of(new String[]{ pgtCallbackUrl })))` 白名单精确匹配自己一层;
    虽可用 `setAcceptAnyProxy(true)`,但生产不推荐(失掉代理代数约束)。
14. **浏览器链登出 CSRF 自愈**(2026-11-09 实录,用户实测):客户端重启/会话过期后,
    浏览器停留的旧页面里 `_csrf` 失效,`POST /logout` 被 CSRF 拒 → Whitelabel 403
    死路。浏览器链 `exceptionHandling.accessDeniedHandler` 对该类拒绝重定向 `/`:
    匿名被入口点送去 CAS 登录,已登录则首页重渲染出新 `_csrf`;其它真·越权仍 403。
    无头复放验证:stale csrf 登出 → 302 回首页(新 `_csrf` 可用),正确 csrf 登出 →
    终点 `http://localhost:8084/cas/logout`(SLO 正常推送)。
15. **服务端基座从 war-overlay 迁到 webapp-init(classpath 版)**(2026-11-09 本次,
    起因:用户要求 `spring-boot:run` 可启动):老形态(cas-server-webapp war +
    maven-war-plugin overlay)的 WEB-INF 内容进不了 `spring-boot:run` 的 classpath、
    只能打包后 `java -jar`;官方 8.0 overlay 模板(Gradle)现行为 `cas-server-webapp-init`
    —— 整个 webapp 以 jar/classpath 进来,spring-boot:run 与 repackage exec war 双通道,
    ResourceManager 上官方 Gradle `run` 任务其实跑的是构建物 war,与 java -jar 等价。
    迁移(试错链,全部字节码/依赖树实证):
    ① `webapp-init` 的 pom 对几乎所有依赖 exclude 日志桥(Spring Framework 7 已无
    `spring-jcl`;官方 webapp war 用的是原生 `commons-logging:1.3.5`)→ 显式补
    commons-logging 1.3.5,否则 SpringApplication 类初始化即
    `NoClassDefFoundError` LogFactory;
    ② webapp-init 引 `cas-server-core-web-api` 是 runtime scope(编译期不可见)→
    本模块显式 compile 依赖 CasWebSecurityConfigurer 所在构件;
    ③ **webapp-init 的 Maven pom 是"浅"依赖图**(Gradle 模块元数据才带全类路径,
    Maven 解析后缺 `cas-server-core`/`core-authentication`/`core-webflow`/
    `support-webconfig`/`thymeleaf`/`themes`/`person-directory`/`actions`/`pm`/
    `validation` 等 180+ 构件;症状 multitenancy 启动即缺
    `casConfigurationCipherExecutor`,其提供方 `CasCoreBaseEnvironmentConfiguration`
    的 feature 条件/装配面未满足)→ 按官方 war WEB-INF/lib 差集补 18 个顶层模块,
    差集清零(仅剩 69 个 jar 为 Boot 4.1.2 BOM 版本偏移);
    ④ 日志必须 log4j2 单链:Boot starter-logging 的 `log4j-to-slf4j` 与 CAS 的
    `log4j-slf4j2-impl` 同时作为 slf4j Provider 会抛
    `log4j-slf4j2-impl cannot be present with log4j-to-slf4j` → 排除
    spring-boot-starter-logging;
    ⑤ 配置资源从 `src/main/webapp/WEB-INF/classes` 迁到 `src/main/resources/`
    (内容不变);⑥ 发现 `src/main/java` 曾被误清(target 残留 javap 反编译重建
    `CasP3ProxyEndpointSecurityAutoConfiguration` `/p3/proxy` 授权豁免及其
    AutoConfiguration.imports 注册)。
    验证:spring-boot:run(8.9s 启动)、exec war java -jar(15.9s 启动)两通道均
    `Started CasWebApplication`;it 七跳(CasFullFlowIntegrationTest)全绿;
    exec war 通道复放 JDBC 登录 + /p3/serviceValidate 属性释放成功。
