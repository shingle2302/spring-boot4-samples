package com.example.sb4.it;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Paths;

/**
 * 二期:跨模块联调的"应用矩阵"启动器。
 *
 * <p>同一 JVM 内用 {@link SpringApplicationBuilder} 真实起各模块应用上下文
 * (不是 mock,是带真实网络端口的容器),端口沿用各模块 application.yml:
 * <ul>
 *   <li>oauth2-server → 9000(固定,授权码/token/jwks 都在这个端口)</li>
 *   <li>login → 8081(固定:授权服务器 yaml 为 demo-web 预注册的回调
 *       redirect-uris 是 http://localhost:8081/login/oauth2/code/demo-web)</li>
 *   <li>oauth2-resource → 8082(固定:出站 token-uri 写死 9000)</li>
 * </ul>
 *
 * <p>配置加载用 {@code spring.config.location} 指向兄弟模块的 {@code target/classes} 目录:
 * 其一,拿到的是"模块真实发布的 yaml";其二,三个 jar 都带同名 application.yml,
 * 不过 location 就不会把别的模块配置张冠李戴。
 *
 * <p>两个测试类的启动/关闭彼此独立(surefire 串行执行,端口释放后才被下一个复用)。
 */
final class EmbeddedApps {

    private EmbeddedApps() {
    }

    /** 内嵌授权服务器(9000)。附赠 IT 专用本地账号(默认 user 随机密码不可自动化)。 */
    static ConfigurableApplicationContext authorizationServer() {
        return new SpringApplicationBuilder(
                        com.example.sb4.oauth2.server.SampleAuthorizationServerApplication.class)
                .properties(configLocationOf("spring-boot4-samples-oauth2-server"))
                .properties(
                        "spring.security.user.name=ituser",
                        "spring.security.user.password=Sb4Demo!2028")
                .run();
    }

    /** 双模式登录应用(8081)。redirect-uri 模板 {baseUrl} 解析出的就是 8081。 */
    static ConfigurableApplicationContext loginServer() {
        return new SpringApplicationBuilder(
                        com.example.sb4.login.LoginSamplesApplication.class)
                .properties(configLocationOf("spring-boot4-samples-login"))
                .run();
    }    /** JWT 资源服务器(8082)。入站 iterator-uri 发现需要 9000 已起(调用方保证顺序)。 */
    static ConfigurableApplicationContext resourceServer() {
        return new SpringApplicationBuilder(
                        com.example.sb4.oauth2.resource.SampleResourceServerApplication.class)
                .properties(configLocationOf("spring-boot4-samples-oauth2-resource"))
                .run();
    }

    /**
     * 三期:CAS 客户端(8085)。service/回调地址已按 8085 注册进 CAS 服务注册表与
     * 演示 yml,故不能换 RANDOM_PORT —— 用模块自身配置原样起,保证协议契约逐字符成立。
     */
    static ConfigurableApplicationContext casClient() {
        return new SpringApplicationBuilder(
                        com.example.sb4.cas.client.CasClientApplication.class)
                .properties(configLocationOf("spring-boot4-samples-cas-client"))
                .run();
    }

    /** surefire 工作目录 = 本模块 basedir,故 ../ 兄弟模块 target/classes 目录可通过文件 URI 加载。 */
    private static String[] configLocationOf(String module) {
        var dir = Paths.get("..", module, "target", "classes").toAbsolutePath().normalize().toUri();
        return new String[]{
                "spring.config.location=optional:" + dir,
                "spring.main.banner-mode=off"};
    }
}
