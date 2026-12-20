# spring-boot4-samples-cas-server

生产实践:**真实 Apereo CAS 8.1.0-RC4 服务端**(classpath 方式,非自实现,非老式 war-overlay),端口 **8084**(context-path=`/cas`)。

> **为何是 8.1.0-RC4**:8.1 是首个基于 **Spring Boot 4.2** 的 CAS 版本(官方 master 分支
> `cas.version=8.1.0-RC4` / `springBootVersion=4.2.0`),与本工程 Boot 4.2.1 同代,消除了
> 早期"Boot 4.2.1 主类 + CAS 8.0.x(Boot 4.1 基线/Framework 7.0.8)"的跨代混搭。
> 注意:8.1.0 目前仍是 RC 预发布,GA 后应升级到正式版。

> 与本模块配套的 CAS 客户端见 `spring-boot4-samples-cas-client`(8085,spring-security-cas);
> 两方联调走真实 SSO 全链路,见下"启动与联调"。

## 形态:官方 webapp-init(classpath 版基底)+ Spring Boot repackage

- **基底**:`org.apereo.cas:cas-server-webapp-init-tomcat:8.1.0-RC4`(官方 overlay 模板
  `appServer=-tomcat` 时用的基底 = `webapp-init` + `spring-boot-starter-tomcat`,与 GitHub
  `apereo/cas-overlay-template` master 分支一致)——整个 CAS webapp 以 **jar/classpath
  形态**传达式进来(主类 `org.apereo.cas.web.CasWebApplication` 与全部 webapp 资源都在),
  因此两条启动通道都通:
  - **开发**:`./mvnw spring-boot:run`(JDK 25),免打包热迭代;
  - **部署**:`spring-boot-maven-plugin` repackage 成可执行 war(`java -jar` 启动,
    MANIFEST 自带 `Main-Class: WarLauncher` + `Start-Class`)。
  早期做法(cas-server-webapp war + maven-war-plugin overlay)只能打包后 `java -jar`
  ——war 的 WEB-INF 内容进不了 `spring-boot:run` 的 classpath,官方模板已弃用。
- 配置即普通 classpath 资源:`src/main/resources/`(不再是 `src/main/webapp/WEB-INF/classes`)。
- **依赖版本防线**:`dependencyManagement` 先导入 `org.apereo.cas:cas-server-support-bom:8.1.0-RC4`
  (对应官方 `enforcedPlatform(CAS BOM)`,强制框架版本),使 Spring Framework 7.1.0 /
  Security 7.2.0 由 CAS BOM 收口,与 CAS 8.1 的 Boot 4.2 基线一致。
  - 仍与官方模板有差异:官方是 Gradle + `enforcedPlatform` 能解析完整 runtime 类路径;
    本工程是 Maven POM(元数据为"浅"依赖图),需显式补若干 CAS 核心模块(见 pom 注释),
    这是 Maven 形态下的必要妥协,不影响功能(已通过真实启动冒烟验证)。

## classpath 配置(打进去的文件)

| 文件 | 作用 |
|---|---|
| `application.properties` | 端口/前缀、JSON 服务注册表、JDBC + REST 双认证源、JPA 票据库、密钥(全部支持环境变量覆盖) |
| `services/*.json` | CAS 服务注册表:8085 客户端的 service 正则、属性释放(ReturnAll)、代理策略(PT 目标限制 8085) |
| `sql/accounts.sql` | H2 认证库幂等建表 + 种子账号(BCrypt) |
| `META-INF/spring.factories` | 生产配置守卫 `CasProductionConfigGuard` 注册(EnvironmentPostProcessor) |
| `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` | `RootRedirectConfig`(根路径 `/` → `/cas/login`)、`RestSupportConfig`(票据序列化忽略认证 failures)注册 |
| `static/css/custom.css` | 全局主题样式:去岩石背景、隐藏官方顶栏/页脚与顶栏 64px 占位(所有视图生效) |
| `static/css/sb4-auth.css` | 登录页与登录成功页共用的品牌主题样式(卡片、页签、输入框、属性表、响应式) |
| `templates/cas-theme-custom/login/casLoginView.html` | 自定义登录页主题(品牌化 UI,演示默认启用) |
| `templates/cas-theme-custom/login/casGenericSuccessView.html` | 自定义登录成功页主题(属性表 username 置顶) |

### 自定义登录页主题

演示默认启用自定义主题 `cas-theme-custom`(`cas.theme.default-theme-name`),登录页是品牌化的
`Spring Boot Samples SSO` 页面(左侧紫色品牌区 + 右侧表单,浅色渐变背景),不再是 CAS 官方默认样式。

**三种登录方式(账号 / 手机号 / 邮箱)**:登录页顶部三个页签切换,每个页签一个输入框。"账号"页签
的输入框就是 webflow 的 `username` 字段本身(`id="username" th:field="*{username}"`,同官方表单
契约,登录失败重渲染时自动回显并切到匹配页签);手机号/邮箱页签提交前由 JS 把标识写入该 `username`
输入框。后端 SQL 用 `WHERE ? IN (username, email, phone)` 单参数同时匹配三列,principal 即用户
输入的标识;`principal-attribute-list` 释放 `username`/`displayName`/`email`/`phone` 四个属性
(`displayName` 由 `display_name` 列映射而来),客户端(cas-client)同样能拿到这四个属性。
三种标识均指向同一账号(见下表),密码通用。**`password` 列只用于 CAS 服务端 BCrypt 校验
(`field-password=password`),属于凭据哈希,永远不会作为属性释放给客户端。**

**根路径与退出跳转**:

- 访问 `https://localhost:8084/` 直接 302 到 `/cas/login`。CAS 的 `context-path=/cas`,根路径 `/`
  不在 DispatcherServlet 映射范围内(会被 Tomcat 直接 404),故用 Tomcat **Engine 级 Valve**
  (`RootRedirectConfig`,经 `AutoConfiguration.imports` 注册——`CasWebApplication` 只扫描
  `org.apereo.cas.web` 包)在路由前拦截 `/` 重定向。
- 登录成功页(`casGenericSuccessView`)改为品牌化主题页,展示 principal 与释放的属性表,并提供"退出登录"按钮。
- 退出登录(CAS `/logout`)通过 `cas.logout.redirect-url=${cas.server.prefix}/login` 302 跳回登录页,
  不再停留在 CAS 默认的注销成功页。
- **属性顺序**:CAS principal 属性 Map 按字母序渲染,`username` 会落到最后。成功页模板里固定把
  `username` 置为第一行;cas-client 首页在 `HomeController` 中用 LinkedHashMap 重排同样置顶。
- **页面布局(防抖动)**:登录/成功页共用 `static/css/sb4-auth.css`。注意**不要把 `body` 设为 flex**:
  CAS layout 的 `main` 会因此变成按内容收缩的 flex 项,卡片宽度随演示提示文字长度变化,切换页签时整卡
  横向抖动。正确做法是让 `body main#main-content` 撑满视口并做居中容器,卡片宽度只由 `max-width`
  决定;演示凭据条固定高度,页签仅做透明度过渡。另外官方包裹层 `.mdc-top-app-bar--fixed-adjust` 的
  64px 顶栏占位需在 `custom.css` 里清零。
- **登录交互增强**:页签支持键盘左右方向键切换;密码框有显示/隐藏切换;演示凭据条支持"填入"一键填充
  当前页签的演示凭据;前端校验错误用页内提示条展示(不再 `alert`)。

### RESTful 认证能力(两种均支持)

pom 引入两个模块:`cas-server-support-rest`(REST 协议票据 API)与
`cas-server-support-rest-authentication`(REST 认证源)。

**1) REST 票据 API(无头客户端,自动装配、无需开关):**

| 方法与路径 | 语义 |
|---|---|
| `POST /cas/v1/tickets` | 表单 `username`/`password` 换 TGT,成功 `201` + `Location`;`Accept: text/plain` 时 body 即 TGT id |
| `POST /cas/v1/tickets/{TGT}` | 表单 `service` 换 ST,成功 `200`,响应体即 ST |
| `GET /cas/v1/tickets/{TGT}` | 查询 TGT 状态(有效 200 / 无效 404),返回 JSON |
| `DELETE /cas/v1/tickets/{TGT}` | 销毁 TGT(单点登出),成功 `200`,返回 JSON(单点登出请求列表) |
| `POST /cas/v1/users` | 表单/JSON `username`/`password` 直接校验凭据,返回 `AuthenticationResult` JSON |

```bash
# 换 TGT(Accept: text/plain → body 直接是 TGT id;不加则返回 HTML 的 TGT Created 页,id 在 Location)
TGT=$(curl -sk -X POST https://localhost:8084/cas/v1/tickets \
  -H 'Accept: text/plain' -d 'username=casdemo&password=Sb4Demo!2028')
ST=$(curl -sk -X POST "https://localhost:8084/cas/v1/tickets/$TGT" \
  -H 'Accept: text/plain' -d 'service=http%3A%2F%2Flocalhost%3A8085%2Flogin%2Fcas')
curl -sk "https://localhost:8084/cas/p3/serviceValidate?service=http%3A%2F%2Flocalhost%3A8085%2Flogin%2Fcas&ticket=$ST"
# 销毁 TGT(注意 DELETE/状态查询 produces JSON,别带 Accept: text/plain,否则 406)
curl -sk -X DELETE -H 'Accept: application/json' "https://localhost:8084/cas/v1/tickets/$TGT"
```

**2) REST 认证源(委托外部用户服务校验):**

CAS 以 HTTP Basic Auth 向 `cas.authn.rest[0].uri` 发起 `POST`;外部服务校验通过返回
`200` + CAS `SimplePrincipal` JSON,失败返回 404(账号不存在 → `AccountNotFoundException`)/
401(密码错误 → `FailedLoginException`)。响应 JSON 必须是(CAS 端默认多态类型
`DefaultTyping.NON_FINAL` + `As.PROPERTY` 要求):

```json
{
  "@class": "org.apereo.cas.authentication.principal.SimplePrincipal",
  "id": "restdemo",
  "attributes": {
    "@class": "java.util.LinkedHashMap",
    "username": ["java.util.ArrayList", ["restdemo"]],
    "displayName": ["java.util.ArrayList", ["样例 REST 用户"]],
    "email": ["java.util.ArrayList", ["restdemo@example.local"]],
    "phone": ["java.util.ArrayList", ["13700137000"]]
  }
}
```

演示用用户服务由 `cas-client` 的 `POST /rest-auth/users/authenticate` 提供(仅收录 `restdemo`,
支持账号/邮箱/手机号,密码同演示密语;生产改 `CAS_DEMO_REST_AUTH_URI` 指向真实用户服务即可)。

**3) 多认证源共存(JDBC + REST):**

- `cas.authn.policy.any.enabled=true` + `cas.authn.jdbc.query[0].order=100`、
  `cas.authn.rest[0].order=200`:按序尝试,前一个失败由 `any` 策略放行到下一个,任一成功即止。
  JDBC 账号 `casdemo`/`employee` 走 JDBC(首个成功即停,不会调用 REST 服务),REST 账号 `restdemo`
  在 JDBC 未命中后走 REST 源。
- 因此 `restdemo` 登录要求 cas-client(8085)在场;仅用 JDBC 账号时可不启动 cas-client。

#### REST 接入踩坑实录(2026-12-20,均有实测证据)

1. **REST 协议与 REST 认证源是两个独立模块**:`cas-server-support-rest` 自动装配 `/v1/tickets`、
   `/v1/users`(无配置开关);`cas-server-support-rest-authentication` 才提供 `cas.authn.rest[0].*`。
   自定义自动配置同样要进 `AutoConfiguration.imports`(`CasWebApplication` 只扫描
   `org.apereo.cas.web` 包);自定义类引用 CAS 内部类型(`DefaultAuthentication`)时,必须在 pom
   显式补 `cas-server-core-authentication-api` 编译依赖,否则编译报"找不到符号"。
2. **Accept 决定 TGT 响应形态**:POST `/v1/tickets` 默认 `Accept: */*` 或 `text/html` 时返回
   HTML 的 "TGT Created" 表单页,TGT id 仍在 `Location` 响应头;要 body 直接拿 TGT id 需显式
   `Accept: text/plain`。换 ST 响应体本就是 ST。而 `DELETE /v1/tickets/{TGT}` 与 TGT 状态查询
   `produces=application/json`,显式带 `Accept: text/plain` 会 406(实测 406;Postman 用默认 `*/*` 即可)。
3. **REST 认证响应 JSON 的多态类型必须写全**:CAS 用开启默认类型的 Jackson 反序列化 `Principal`。
   只给 root `@class` 不够:
   - `attributes` 是 `Map` 接口,缺 `"@class":"java.util.LinkedHashMap"` 报
     `missing type id property '@class' (for POJO property 'attributes')`;
   - 属性值是 `List<Object>`,直接写 `["restdemo"]` 会把 `restdemo` 当类型 id,报
     `Could not resolve type id 'restdemo' as subtype of List<Object>`,必须包成
     `["java.util.ArrayList", ["restdemo"]]`;
   - 属性值必须是数组(即使只有一个值);类型标识 `@class` 会被 Jackson 消费,不会变成释放给客户端的属性。
4. **演示密码哈希复制笔误曾让 REST 源一律 401**:cas-client 控制器里的 BCrypt 哈希从 `accounts.sql`
   复制时错了一个字符(`...BCXrca...` 写成 `...BCRrca...`),CAS 日志表现为 REST 源返回 401。
   演示服务只存 BCrypt 哈希、不存明文;复制哈希务必用真实密码比对验证。
5. **cas-client 的 REST 用户服务要走浏览器安全链的放行**:除 `/proxy-api/**` 外的请求都归浏览器链,
   `/rest-auth/**` 必须 `permitAll()` 且对 POST 豁免 CSRF,否则 CAS 回调会收到 302/403 而不是 JSON;
   控制器自行解析 `Authorization: Basic`(机器调用、无会话/无 Cookie)。cas-client 可执行 jar 是
   `target/*-exec.jar`(`*-SNAPSHOT.jar` 无主清单)。
6. **多处理器回退默认不会自动继续**:CAS 默认无认证策略时,首个处理器抛异常就终止整条链(不会尝试
   下一个);必须显式 `cas.authn.policy.any.enabled=true`(默认 `try-all=false`:首个成功即停,
   失败才续跑),并给每个处理器设唯一 `name` 与明确 `order`。若顺序设反(REST 在前),每个 JDBC
   登录都会先多打一次 REST 用户服务。
7. **回退链的成功认证会携带前面处理器的 failures,JPA 票据注册表因此 500/超长**:这是本次最隐蔽的坑。
   成功兜底后 `DefaultAuthentication.failures` 保留了 JDBC 的 `AccountNotFoundException` /
   `EmptyResultDataAccessException`。JPA 票据把 TGT 序列化为 JSON 写入固定
   `BODY VARCHAR(32000)`:
   - JDBC 在前时,异常 cause 链自引用触发 `Direct self-reference leading to cycle`,换票直接 500;
   - 把 REST 调前面虽绕开自引用,但普通异常序列化出的完整堆栈仍约 35KB,超过 `VARCHAR(32000)`
     入库失败(`Value too long for column "BODY..."`),且每张 TGT 都带上万字节垃圾堆栈。
   正解不是换顺序,而是 `RestSupportConfig` 里的 `JacksonObjectMapperCustomizer` Bean:给
   `DefaultAuthentication` 注册 MixIn `@JsonIgnoreProperties({"failures"})`,票据序列化/反序列化
   都忽略 `failures`(票据本身不需要它;失败细节仍在日志/审计里)。CAS 的 `JacksonObjectMapperFactory`
   会自动发现该 Bean 并应用于票据序列化器(注意 Jackson 3 的 databind 包是 `tools.jackson.databind`,
   注解仍是 `com.fasterxml.jackson.annotation`,customizer 返回 `MapperBuilder<?, ?>`)。

CAS 8 主题机制与本仓库踩坑(均有实测证据):

- **模板路径**:主题模板放 `templates/<theme-name>/<视图名>`。登录视图名是 `login/casLoginView`
  (见 `CasWebflowConstants`),故根目录必须是 `templates/cas-theme-custom/login/casLoginView.html`——
  少一层 `login/` 则 `themeClassLoaderTemplateResolver`(prefix=`templates/%s/`)找不到,静默回退官方模板。
- **表单契约**:自定义 `<form th:object="${credential}" action="login">` 必须保留
  `username`/`password`(`th:field`)与隐藏字段 `execution`(`${flowExecutionKey}`)、
  `_eventId=submit`,否则 webflow 提交被拒。
- **错误提示**:`#fields.hasErrors('*')` 必须放在 `<form th:object>` 作用域**内**,否则抛
  `TemplateProcessingException: Could not bind form errors using expression "*"`,表单整段渲染失败。
- **交互脚本必须放在 `layout:fragment="content"` 内部**:`layout:decorate` 只注入 fragment 内容,
  写在 fragment 外的 `<script>` 会被 Layout Dialect 丢弃——页签点击无反应就是踩了这个坑(最终 HTML
  里根本搜不到脚本)。
- **覆盖官方外观**:官方岩石背景 `--bg-image` 定义在 `fragments/header.html` 的内联样式里,`.bgimage`
  应用它。模板内联 `<style>` 只对单个视图(如登录页)生效——登录成功页(`casGenericSuccessView`)、
  退出页仍会露出岩石背景。正解是放到**全局加载的 CSS**:`cas-theme-default.properties` 的
  `cas.standard.css.file=/css/cas.css,/css/custom.css`,在应用里放 `static/css/custom.css`
  覆盖(同 classpath 路径,应用资源优先)即可对所有视图生效。`#app-bar`/`#casFooter` 同理隐藏。
  `cas.footer.show` 这类 theme 属性在 8.1 属类型绑定无效(误写会 fail-fast: `cas.footer.show left unbound`)。
- **主题属性文件**是 classpath 根部的 `cas-theme-<name>.properties`(jar 内有 `cas-theme-default.properties`
  与空的 `cas-theme-custom.properties`),**不在** `templates/<theme-name>/` 下;`cas.theme.default-theme-name`
  决定加载哪个主题,主题配置可覆写 `cas.standard.css.file`、`cas.successful-login.display-attributes` 等。
  生产换主题时按此结构替换即可。

## 演示账号

| 账号 | 手机号 | 邮箱 | 密码 | 说明 |
|---|---|---|---|---|
| `casdemo` | `13800138000` | `casdemo@example.local` | `Sb4Demo!2028` | 普通用户(演示密语,与我仓其它模块一致,JDBC 源) |
| `employee` | `13900139000` | `employee@example.local` | `Sb4Demo!2028` | 员工(同密码,验证批量,JDBC 源) |
| `restdemo` | `13700137000` | `restdemo@example.local` | `Sb4Demo!2028` | 演示 REST 认证源账号(仅存在于 cas-client REST 用户服务,不在 H2) |

三种标识(账号/手机号/邮箱)均可登录同一账号,密码通用。H2 内存库 + `DB_CLOSE_DELAY=-1`:
进程存活期数据稳定;重启即重置(RUNSCRIPT 幂等)。

## CAS 8 生产要点(踩坑实录)

1. **CAS 8 已移除** `cas-server-support-jdbc-ticket-registry`(老 6.x 名称),持久化票据的正解是
   `cas-server-support-jpa-ticket-registry`(自带 hibernate/jpa-util/jdbc-drivers 传递依赖)。
2. **属性释放策略类名是 `ReturnAllAttributeReleasePolicy`**(注意单数 Attribute;早期文档的双数名已失效)。
3. **BOM 先行**:不导入 cas BOM 时,classpath/war 里会出现同一构件两个版本并存的 jar。
4. **`cas.http-client.allow-local-urls` 默认 true**(CAS 8 已放宽,PGT 回调 http://localhost 无需显式配置)。
5. **key 的字节长度语义(本段最重要的一条)**:key 字符串会被 jose4j 的 `oct`-JWK 按
   **Base64 解码**取原始字节,长度必须匹配密码学要求 —— TGC(A256CBC-HS512 / HS512)
   加密与签名都要 **Base64(64 字节随机数)**;webflow(AES-128-GCM + HS512)加密要
   **Base64(16 字节)**、签名 **Base64(64 字节)**。给"512 个十六进制字符"这类想当然的
   长格式反而解出 3072 bit,CAS 打印 `Invalid key for dir with A256CBC-HS512...` 后
   **静默退化为每进程随机 key**:kid 每次重启漂移、登出读回 TGC 抛
   `DecryptionException`、TGT 取不到,SLO 等所有"依赖已发 cookie 再解回来"的功能全部失效。
   本模块 properties 内嵌的演示 key 已按正确长度生成(生产用同名环境变量覆盖)。
6. **JDBC 认证成对依赖 + 冒号映射**:`cas-server-support-jdbc-authentication`(handler)
   与 `cas-server-support-jdbc`(AutoConfiguration)必须同时引入;属性列映射分隔符是
   `:` 不是老文档的 `->`(`display_name:displayName,email:email`)。
7. **webapp-init 的 Maven pom 是"浅"依赖图**:Gradle 元数据变体才带全 runtime 类路径,
   Maven 解析后缺 180+ 官方 webapp 构件(`cas-server-core/core-authentication/core-webflow/
   support-webconfig/thymeleaf/themes/person-directory/actions/pm/validation...`),典型症状
   是 multitenancy 启动即缺 `casConfigurationCipherExecutor` bean。本模块 pom 以
   **官方 webapp war 的 WEB-INF/lib 对照差集**补齐 18 个顶层 CAS 模块(两批,见 pom 注释),
   使 spring-boot:run 与 exec war 的 classpath 面与官方 war 对齐(框架版本由 CAS BOM
   收口,与 Boot 4.2 基线一致)。
8. **日志必须是 log4j2 单链**:CAS 自带 `log4j-slf4j2-impl` 作为 slf4j Provider;
   Boot 默认的 `log4j-to-slf4j`(starter-logging 传递)与之同时在场会互相反向桥接,
   log4j2 校验直接抛 `log4j-slf4j2-impl cannot be present with log4j-to-slf4j` →
   启动死。解法:对本模块显式声明的 Boot starter 排除 `spring-boot-starter-logging`。
   另:cas-server-webapp-init 的 pom 全线 exclude 了日志桥(沿途也 exclude
   spring-jcl,Spring Framework 7 已无该构件),SpringApplication 类初始化需要
   `org.apache.commons.logging.LogFactory` → 必须显式补原生
   `commons-logging:1.3.5`(与官方 webapp war 的 WEB-INF/lib 同构件)。

## 启动期修复实录

这个模块比朴素 Spring Boot 应用多一类问题:**webapp 大半不是我们的代码,行为都藏在
官方 jar 里**。启动链上先后出现过 6 个独立的坑,均已固化进配置:

| 症状 | 根因 | 固化(`application.properties` / pom) |
|---|---|---|
| `MissingWebServerFactoryBeanException` | central `cas-server-webapp` 无内嵌容器 | pom 补 `spring-boot-starter-tomcat` |
| `BeanDefinitionOverrideException` | CAS 消息源/Boot 消息源同名 | `spring.main.allow-bean-definition-overriding=true` |
| 启动即要求 datadog apiKey 等 | webapp 捆 12 个 Micrometer registry | 12 个 `management.*.metrics.export.enabled=false` |
| `DataSourceHealthContributor...` 断言失败 | CAS 自建连接池不算标准 DataSource | `management.health.db.enabled=false` |
| 登录必然 401,handler 只有 Proxy |jdbc 认证_auto config 在另一 jar | pom 成对引 `cas-server-support-jdbc` |
| 登出 SLO 不推送、kid 漂移 | key 长度错 → 每进程随机 key | key 用 Base64(正确字节数),见上第 5 点 |

演示为**HTTPS 拓扑**(自签证书,`cas.tgc.secure=true`;生产换 CA 证书,
JDK 25 运行要求见下"启动与联调")。

详细排障过程与字节码级证据见 `docs/plans/2026-11-01-cas-sso-design.md` 的"实施记录"
(第 8-12 条:启动修复链、JDBC 成对依赖与冒号映射、`/proxy` 端点、key 字节长度、模板撞名)。

## 启动与联调

> **JDK 要求**:CAS 8.1 官方构件全部以 **Java 25** 字节码编译(class file 69),
> 本模块又有 Java 源码(`CasProductionConfigGuard`,实现 Spring Boot 的
> `EnvironmentPostProcessor`),因此**编译与运行本模块都必须用 JDK 25**。pom 内置
> `skip-on-jdk-below-25` profile:JDK < 25 时自动跳过本模块的编译/测试,所以日常
> `./mvnw test`(工程默认 JDK 21)整体回归不受影响(it 模块 CAS 联调按 8084 探活跳过);
> 需要用 JDK 25 单独构建/运行本模块时才完整编译。

```bash
# 开发:spring-boot:run(免打包;server 必须 JDK 25)
JAVA_HOME=<jdk25-home> ./mvnw -f spring-boot4-samples-cas-server/pom.xml spring-boot:run

# 部署:exec war + java -jar(同一条 classpath,MANIFEST 自带主类)
./mvnw -f spring-boot4-samples-cas-server/pom.xml clean package
JAVA_HOME=<jdk25-home> java -Xmx1g -jar spring-boot4-samples-cas-server/target/*.war
# 探活(自签证书用 -k 忽略告警):curl -sk -o /dev/null -w '%{http_code}\n' https://localhost:8084/cas/login   → 200(登录页)
```

> 演示默认即 HTTPS(自签证书 `security/cas.p12`),无需额外参数。自签证书浏览器/客户端会告警,
> 联调需信任该证书或跳过校验;生产必须换 CA 证书。证书可用 `CAS_DEMO_TLS_KEY_STORE` /
> `CAS_DEMO_TLS_KEY_STORE_PASSWORD` 等环境变量覆盖。

从本模块 properties 中用环境变量覆盖全部密钥(演示值**仅限本仓库联调**):

| 环境变量 | 用途 | 默认演示值 |
|---|---|---|
| `CAS_DEMO_TGC_ENCRYPTION_KEY` / `CAS_DEMO_TGC_SIGNING_KEY` | TGC Cookie 加密/签名 | 随仓库内嵌 |
| `CAS_DEMO_WEBFLOW_ENCRYPTION_KEY` / `CAS_DEMO_WEBFLOW_SIGNING_KEY` | Webflow 状态加密/签名 | 随仓库内嵌 |

日常回归**不要求**本模块在场:reactor `./mvnw test` 中的 it 模块 CAS 测试按
8084 端口探活自动跳过(见 `spring-boot4-samples-it/.../CasFullFlowIntegrationTest`)。

## 生产部署(profile=production)

默认配置(上面的 `application.properties`)是**演示级**:HTTP + `cas.tgc.secure=false` +
H2 内存库 + 仓库内嵌演示密钥,只适合本地联调。**生产必须用独立 profile 启动**:

```bash
JAVA_HOME=<jdk25-home> java -jar spring-boot4-samples-cas-server/target/*.war \
  --spring.profiles.active=production
```

`application-production.properties` 与演示配置彻底隔离,生产级能力按 **CAS 官方建议**
逐条落地:

| 维度 | 演示默认 | production profile | 官方依据 |
|---|---|---|---|
| 传输 | HTTP,TGC `secure=false` | **应用内 TLS**(`server.ssl.*`),TGC `Secure+HttpOnly+SameSite=LAX` | TGC Cookie 安全指南 |
| 认证库 | H2 内存库 | **外部 DB**(`${CAS_AUTHN_DB_*}`),PostgreSQL/MySQL | — |
| 票据库 | H2 内存库 | **外部 DB**(`${CAS_TICKET_DB_*}`),`ddl-auto=validate` + 独立加密密钥 + 连接池 sizing | JPA Ticket Registry 官方建议 |
| 票据策略 | 默认 | TGT 2h/8h、ST 10s 一次性,显式声明便于审计 | 官方默认值 |
| 服务注册表 | classpath 内嵌 | **外置目录**+ watcher;不导入 CAS 默认服务定义 | Service Management 官方建议 |
| 认证安全 | 无限流 | 失败 5 次/60s 锁定 300s,防暴力破解 | CAS throttle 官方建议 |
| 监控 | 12 个 registry 全关 | Prometheus 仅内网 IP 可访问,其余端点默认 DENY | 端点安全访问策略 |
| 运维 | — | 优雅停机 30s;CAS overlay 必需的 Bean 覆盖开关保留 | — |

### 启动前必须准备

1. **TLS 证书库**(PKCS12)。本仓库已生成一份**本地自签证书**用于联调(私钥,已在
   `.gitignore` 中忽略,不入库):

   | 项 | 值 |
   |---|---|
   | 路径 | `spring-boot4-samples-cas-server/security/cas.p12` |
   | 密码 | `BPZSNiLkwEZnzro` |
   | alias / 类型 | `cas` / PKCS12 |
   | SAN | `localhost`、`127.0.0.1` |
   | 有效期 | 365 天 |

   自签证书浏览器/客户端会告警,仅用于本地联调;生产必须换 CA 证书。自行重新生成:

   ```bash
   keytool -genkeypair -alias cas -keyalg RSA -keysize 2048 \
     -storetype PKCS12 -keystore security/cas.p12 -validity 365 \
     -dname "CN=localhost, OU=CAS, O=Spring Boot Samples, L=Unknown, ST=Unknown, C=CN" \
     -ext "SAN=dns:localhost,ip:127.0.0.1"
   ```

   生产 CA 证书示例(写到系统目录):

   ```bash
   keytool -genkeypair -alias cas -keyalg RSA -keysize 2048 \
     -storetype PKCS12 -keystore /etc/cas/cas.p12 -validity 365
   ```

2. **外部数据库**:认证库与票据库各建一个 schema,由 DBA 建表(票据表结构见 CAS JPA
   模块;认证库至少含查询所用的账号表)。驱动已随 war 打包(PostgreSQL 42.7.15 /
   MySQL Connector/J 26.10.0),通过 `CAS_AUTHN_DB_DRIVER` / `CAS_TICKET_DB_DRIVER`
   切换(默认 PostgreSQL)。

3. **服务注册表**:把 `src/main/resources/services/*.json` 中的 serviceId 正则从
   `localhost:8085` 改为生产客户端域名,放到外置目录。

4. **密钥**:生成稳定且长度正确的 Base64 密钥(长度错会导致 CAS 静默回退随机 key,
   SLO/TGC 失效,见上文第 5 点)。**集群部署所有节点必须共用同一组 key**:

   ```bash
   openssl rand -base64 64   # TGC 加/解密、webflow 签名、票据签名
   openssl rand -base64 16   # webflow 加密、票据加密
   ```

5. **票据库建表**:生产用 `ddl-auto=validate`,需先由 DBA 按 CAS JPA 实体建表
   (或临时用 `CAS_TICKET_DB_DDL_AUTO=update` 首次生成后切回 validate)。官方明确警告
   `update` 可能产生无效 DB 状态,仅建议首次引导使用。

### 必填环境变量(缺失即 fail-fast)

production profile 由 `CasProductionConfigGuard`(EnvironmentPostProcessor,在所有 bean
创建前)集中校验,缺失任一项直接终止启动并列出清单,不会静默回退演示值。守卫还会
**校验每个密钥 Base64 解码后的字节长度**(TGC 64B、webflow 16B/64B、票据 16B/64B),
长度或格式错误同样拒绝启动 —— 这正是 CAS 官方反复强调的头号生产事故诱因。

| 环境变量 | 用途 |
|---|---|
| `CAS_TLS_KEY_STORE` / `CAS_TLS_KEY_STORE_PASSWORD` | HTTPS 证书库路径/密码 |
| `CAS_SERVICE_REGISTRY_DIR` | 外置服务注册表目录 |
| `CAS_AUTHN_DB_URL` / `_USER` / `_PASSWORD` | 认证源外部 DB |
| `CAS_TICKET_DB_URL` / `_USER` / `_PASSWORD` | 票据库外部 DB |
| `CAS_TGC_ENCRYPTION_KEY` / `CAS_TGC_SIGNING_KEY` | TGC Cookie 密钥(Base64 64B) |
| `CAS_WEBFLOW_ENCRYPTION_KEY` / `CAS_WEBFLOW_SIGNING_KEY` | Webflow 状态密钥(16B/64B) |
| `CAS_TICKET_CRYPTO_ENCRYPTION_KEY` / `_SIGNING_KEY` | JPA 票据库加密密钥(16B/64B) |

可选覆盖(节选):
- 地址/TLS:`CAS_SERVER_HOST` / `CAS_SERVER_PORT`(默认 `cas.example.org:443`)、
  `CAS_TLS_KEY_STORE_TYPE`(PKCS12)、`CAS_TLS_KEY_ALIAS`(cas)
- Cookie:`CAS_TGC_SAME_SITE`(LAX)、`CAS_TGC_DOMAIN`、`CAS_TGC_PIN_TO_SESSION`(true)、
  `CAS_TGC_ALLOWED_IPS`
- DB:`CAS_AUTHN_DB_DRIVER` / `CAS_TICKET_DB_DRIVER`(PostgreSQL)、`CAS_AUTHN_DB_SQL`、
  `CAS_TICKET_DB_DIALECT`、`CAS_TICKET_DB_DDL_AUTO`(validate)、
  `CAS_TICKET_DB_FAIL_FAST_TIMEOUT`(30000ms)、
  `CAS_TICKET_POOL_MIN/MAX/MAX_WAIT`(6/18/PT5S)、`CAS_AUTHN_BCRYPT_STRENGTH`(10)
- 票据策略:`CAS_TGT_TTL`(PT2H)、`CAS_TGT_MAX_TTL`(PT8H)、`CAS_ST_TTL`(PT10S)
- 限流:`CAS_THROTTLE_THRESHOLD`(5)、`CAS_THROTTLE_RANGE`(60)、`CAS_THROTTLE_WINDOW`(300)
- 监控:`CAS_MONITOR_PROM_ACCESS`(IP_ADDRESS)、`CAS_MONITOR_PROM_IPS`(127.0.0.1,10.0.0.0/8)

守卫逻辑有单元测试(`CasProductionConfigGuardTests`,6 个用例:演示放行、生产缺失、
全量通过、空白值、密钥长度错误、非 Base64),用 JDK 25 运行:

```bash
JAVA_HOME=<jdk25-home> ./mvnw -f spring-boot4-samples-cas-server/pom.xml test
```

> 若改用前置反代(负载均衡)终结 TLS:关闭 `server.ssl.*`、开启
> `server.forward-headers-strategy=framework`,`cas.server.name` 仍须是用户可见的
> `https://` 地址,TGC `secure=true` 保持不变。
> **CAS 8.1 注意**:转发头现遵循 Boot 4.2 语义——`X-Forwarded-Prefix` 默认被忽略,
> 若反代挂在非根路径需显式开启;内嵌 Tomcat 仅在 framework 策略下应用这些头。

### 官方依据

本轮生产化逐条对照 Apereo CAS 8 官方文档(https://apereo.github.io/cas/8.1.x/);
集成形态对照官方 overlay 模板(https://github.com/apereo/cas-overlay-template, master 分支)。

**8.1 升级注意项**(官方 "Before You Upgrade",已逐条核对本项目):

- **theme-builder 默认开启** → 生产已在 `application-production.properties` 显式
  `cas.theme-builder.enabled=false`(官方 Action 项,避免在线主题编辑能力暴露)。
- **转发头遵循 Boot 4.2** → 见上方反代说明(`X-Forwarded-Prefix` 默认忽略)。
- **其它 8.1 变更**(SAML2 NameID、OIDC Federation、WebAuthn L3、multitenancy 隔离、
  CosmosDb registry 移除、转瞬 session ticket 5min 等)→ 本项目未使用对应功能,不受影响。
- **配置属性兼容**:现有 56 个 `cas.*` 生产属性在 8.1 元数据中全部存在,无失效项。

- **JPA Ticket Registry**(`ticketing/JPA-Ticket-Registry.html`):生产 `ddl-auto` 用
  `validate`/`none` 而非 `update`;`health-query` 仅旧式 DB 需要;池 `suspension` 默认
  关闭;DB 用户需足够权限处理 schema。
- **Service Management**(`services/Service-Management.html`):显式确认
  `init-from-json`/`init-default-services`,避免导入默认服务;内嵌资源时关闭 watcher;
  保持 `index-services=true`。
- **票据加密**:JPA registry 默认 `crypto.enabled=true`,集群所有节点必须共用同一组
  key,否则故障转移后 SSO 失效;签名与加密应同时开启。
- **密钥长度**:CAS 反复警告长度不符会静默回退随机 key(表现为 TGC 解不开、SLO 失效),
  故守卫增加 Base64 解码后字节长度校验。
- **端点安全**:`cas.monitor.endpoints.endpoint.[key].access` 默认 `DENY`,支持
  `ANONYMOUS`/`AUTHENTICATED`/`IP_ADDRESS` 等;本配置按最小权限放行。
