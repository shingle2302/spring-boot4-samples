# spring-boot4-samples-cas-server

生产实践:**真实 Apereo CAS 8.0.3 服务端**(classpath 方式,非自实现,非老式 war-overlay),端口 **8084**(context-path=`/cas`)。

> 与本模块配套的 CAS 客户端见 `spring-boot4-samples-cas-client`(8085,spring-security-cas);
> 两方联调走真实 SSO 全链路,见下"启动与联调"。

## 形态:官方 webapp-init(classpath 版基底)+ Spring Boot repackage

- **基底**:`org.apereo.cas:cas-server-webapp-init:8.0.3`(central/官方 8.0 overlay 模板
  现行推荐,与 GitHub `apereo/cas-overlay-template` 8.0 分支一致)——整个 CAS webapp
  以 **jar/classpath 形态**传达式进来(主类 `org.apereo.cas.web.CasWebApplication`
  与全部 webapp 资源都在),因此两条启动通道都通:
  - **开发**:`./mvnw spring-boot:run`(JDK 25),免打包热迭代;
  - **部署**:`spring-boot-maven-plugin` repackage 成可执行 war(`java -jar` 启动,
    MANIFEST 自带 `Main-Class: WarLauncher` + `Start-Class`)。
  早期做法(cas-server-webapp war + maven-war-plugin overlay)只能打包后 `java -jar`
  ——war 的 WEB-INF 内容进不了 `spring-boot:run` 的 classpath,官方模板已弃用。
- 配置即普通 classpath 资源:`src/main/resources/`(不再是 `src/main/webapp/WEB-INF/classes`)。
- **依赖版本防线**:`dependencyManagement` 先导入 `org.apereo.cas:cas-server-support-bom:8.0.3`
  (管理 945 个构件),避免父 POM(Boot 4.1.2)把传递依赖钉成 7.1.x/4.1.x 系版本,
  与 CAS 8.0.3 的选型(Boot 4.1.0 基线)撞车。

## classpath 配置(打进去的文件)

| 文件 | 作用 |
|---|---|
| `application.properties` | 端口/前缀、JSON 服务注册表、JDBC 认证源、JPA 票据库、密钥(全部支持环境变量覆盖) |
| `services/*.json` | CAS 服务注册表:8085 客户端的 service 正则、属性释放(ReturnAll)、代理策略(PT 目标限制 8085) |
| `sql/accounts.sql` | H2 认证库幂等建表 + 种子账号(BCrypt) |
| `META-INF/spring/....AutoConfiguration.imports` | 自定义自动装配注册(`/p3/proxy` 授权豁免,见 `CasP3ProxyEndpointSecurityAutoConfiguration`) |

## 演示账号

| 账号 | 密码 | 说明 |
|---|---|---|
| `casdemo` | `Sb4Demo!2028` | 普通用户(演示密语,与我仓其它模块一致) |
| `employee` | `Sb4Demo!2028` | 员工(同密码,验证批量) |

H2 内存库 + `DB_CLOSE_DELAY=-1`:进程存活期数据稳定;重启即重置(RUNSCRIPT 幂等)。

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
   使 spring-boot:run 与 exec war 的 classpath 面与官方 war 对齐(仅 69 个 jar 为
   Boot 4.1.2 BOM 的版本偏移,功能等价)。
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

演示为**纯 HTTP 拓扑**(`cas.tgc.secure=false`;生产 HTTPS 应回 true,
JDK 25 运行要求见下"启动与联调")。

详细排障过程与字节码级证据见 `docs/plans/2026-11-01-cas-sso-design.md` 的"实施记录"
(第 8-12 条:启动修复链、JDBC 成对依赖与冒号映射、`/proxy` 端点、key 字节长度、模板撞名)。

## 启动与联调

> **JDK 要求(实施修正)**:CAS 8.0.3 官方构件全部以 **Java 25** 字节码编译(class file 69,
> 本仓已用字节码头核实),运行本 war 需要 **JDK 25 JVM**(17/21 会抛
> `UnsupportedClassVersionError`)。注意 Casa 日常 reactor 回归不受影响——
> 编译与测试(`./mvnw test`)照旧用工程默认 JDK 21,仅"运行 CAS"用 25。

```bash
# 开发:spring-boot:run(免打包;server 必须 JDK 25)
JAVA_HOME=<jdk25-home> ./mvnw -f spring-boot4-samples-cas-server/pom.xml spring-boot:run

# 部署:exec war + java -jar(同一条 classpath,MANIFEST 自带主类)
./mvnw -f spring-boot4-samples-cas-server/pom.xml clean package
JAVA_HOME=<jdk25-home> java -Xmx1g -jar spring-boot4-samples-cas-server/target/*.war
# 探活:curl -o /dev/null -w '%{http_code}\n' http://localhost:8084/cas/login   → 200(登录页)
```

从本模块 properties 中用环境变量覆盖全部密钥(演示值**仅限本仓库联调**):

| 环境变量 | 用途 | 默认演示值 |
|---|---|---|
| `CAS_DEMO_TGC_ENCRYPTION_KEY` / `CAS_DEMO_TGC_SIGNING_KEY` | TGC Cookie 加密/签名 | 随仓库内嵌 |
| `CAS_DEMO_WEBFLOW_ENCRYPTION_KEY` / `CAS_DEMO_WEBFLOW_SIGNING_KEY` | Webflow 状态加密/签名 | 随仓库内嵌 |

日常回归**不要求**本模块在场:reactor `./mvnw test` 中的 it 模块 CAS 测试按
8084 端口探活自动跳过(见 `spring-boot4-samples-it/.../CasFullFlowIntegrationTest`)。
