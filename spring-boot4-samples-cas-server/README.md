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

> **JDK 要求**:CAS 8.0.3 官方构件全部以 **Java 25** 字节码编译(class file 69),
> 本模块又有实现 CAS 扩展点的 Java 源码(`CasP3ProxyEndpointSecurityAutoConfiguration`、
> `CasProductionConfigGuard`),因此**编译与运行本模块都必须用 JDK 25**。pom 内置
> `skip-on-jdk-below-25` profile:JDK < 25 时自动跳过本模块的编译/测试,所以日常
> `./mvnw test`(工程默认 JDK 21)整体回归不受影响(it 模块 CAS 联调按 8084 探活跳过);
> 需要用 JDK 25 单独构建/运行本模块时才完整编译。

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

1. **TLS 证书库**(PKCS12,示例为自签,生产用 CA 证书):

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

### 官方依据

本轮生产化逐条对照 Apereo CAS 8 官方文档(https://apereo.github.io/cas/8.0.x/):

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
