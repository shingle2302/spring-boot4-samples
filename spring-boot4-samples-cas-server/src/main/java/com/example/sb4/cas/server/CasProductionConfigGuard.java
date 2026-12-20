package com.example.sb4.cas.server;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 生产 profile 的 fail-fast 配置守卫。
 *
 * <p>在环境准备阶段({@link EnvironmentPostProcessor},早于任何 bean 创建与占位符解析)
 * 检查 {@code production} profile 下的必填环境变量:证书库、外部 DB、密钥、服务注册表目录。
 * 缺失任一项即以一条集中、友好的异常终止启动,避免:
 * <ul>
 *   <li>Spring 占位符解析失败时抛出分散、难读的错误;</li>
 *   <li>更糟的情况——密钥为空时 CAS 回退到"每次启动随机 key",导致 TGC 解不开、
 *       SLO 失效等只能在运行期暴露的隐蔽故障。</li>
 * </ul>
 *
 * <p>除非空校验外,还按 CAS 官方要求校验每个密钥 Base64 解码后的字节长度(见
 * {@link #EXPECTED_KEY_BYTES})。CAS 官方反复强调:密钥长度不符时 jose4j 会静默接受
 * 但密码学强度不对,或被 CAS 回退成随机 key——这是生产 SSO 事故的头号诱因。
 *
 * <p>执行顺序:显式 {@code @Order(ConfigDataEnvironmentPostProcessor.ORDER + 1)},
 * 确保 profile 已由 ConfigData 激活(否则 {@code acceptsProfiles} 判断不到),
 * 又在随机值/JSON 等其它 EPP 之前完成校验。
 *
 * <p>演示默认(application.properties)不激活本守卫,保证开箱即用与联调测试不受影响。
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 11)
public class CasProductionConfigGuard implements EnvironmentPostProcessor {

    private static final String PROFILE = "production";

    /** 必填环境变量 → 用途说明(生产缺失即拒绝启动)。 */
    private static final Map<String, String> REQUIRED = new LinkedHashMap<>();

    /** 密钥环境变量 → 期望的 Base64 解码后字节数(CAS key-size 与 jose4j 算法要求)。 */
    private static final Map<String, Integer> EXPECTED_KEY_BYTES = new LinkedHashMap<>();

    static {
        REQUIRED.put("CAS_TLS_KEY_STORE", "HTTPS 证书库路径(server.ssl.key-store)");
        REQUIRED.put("CAS_TLS_KEY_STORE_PASSWORD", "HTTPS 证书库密码(server.ssl.key-store-password)");
        REQUIRED.put("CAS_SERVICE_REGISTRY_DIR", "外置服务注册表目录(cas.service-registry.json.location)");
        REQUIRED.put("CAS_AUTHN_DB_URL", "认证源外部 DB JDBC URL");
        REQUIRED.put("CAS_AUTHN_DB_USER", "认证源外部 DB 用户名");
        REQUIRED.put("CAS_AUTHN_DB_PASSWORD", "认证源外部 DB 密码");
        REQUIRED.put("CAS_TICKET_DB_URL", "票据库外部 DB JDBC URL");
        REQUIRED.put("CAS_TICKET_DB_USER", "票据库外部 DB 用户名");
        REQUIRED.put("CAS_TICKET_DB_PASSWORD", "票据库外部 DB 密码");
        REQUIRED.put("CAS_TGC_ENCRYPTION_KEY", "TGC Cookie 加密密钥");
        REQUIRED.put("CAS_TGC_SIGNING_KEY", "TGC Cookie 签名密钥");
        REQUIRED.put("CAS_WEBFLOW_ENCRYPTION_KEY", "Webflow 状态加密密钥");
        REQUIRED.put("CAS_WEBFLOW_SIGNING_KEY", "Webflow 状态签名密钥");
        REQUIRED.put("CAS_TICKET_CRYPTO_ENCRYPTION_KEY", "JPA 票据库加密密钥");
        REQUIRED.put("CAS_TICKET_CRYPTO_SIGNING_KEY", "JPA 票据库签名密钥");

        // AES-128 加密 = 16B;A256CBC-HS512 / HS512 签名 = 64B
        EXPECTED_KEY_BYTES.put("CAS_TGC_ENCRYPTION_KEY", 64);
        EXPECTED_KEY_BYTES.put("CAS_TGC_SIGNING_KEY", 64);
        EXPECTED_KEY_BYTES.put("CAS_WEBFLOW_ENCRYPTION_KEY", 16);
        EXPECTED_KEY_BYTES.put("CAS_WEBFLOW_SIGNING_KEY", 64);
        EXPECTED_KEY_BYTES.put("CAS_TICKET_CRYPTO_ENCRYPTION_KEY", 16);
        EXPECTED_KEY_BYTES.put("CAS_TICKET_CRYPTO_SIGNING_KEY", 64);
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.acceptsProfiles(Profiles.of(PROFILE))) {
            return;
        }
        List<String> missing = new ArrayList<>();
        List<String> invalid = new ArrayList<>();
        REQUIRED.forEach((key, desc) -> {
            String value = environment.getProperty(key);
            if (value == null || value.isBlank()) {
                missing.add(key + "  (" + desc + ")");
            }
        });
        EXPECTED_KEY_BYTES.forEach((key, expectedBytes) -> {
            String value = environment.getProperty(key);
            if (value == null || value.isBlank()) {
                return; // 已在 missing 中报告
            }
            int actualBytes;
            try {
                actualBytes = Base64.getDecoder().decode(value.trim()).length;
            } catch (IllegalArgumentException ex) {
                invalid.add(key + "  不是合法 Base64(生成命令:openssl rand -base64 " + expectedBytes + ")");
                return;
            }
            if (actualBytes != expectedBytes) {
                invalid.add(key + "  解码后为 " + actualBytes + " 字节,应为 " + expectedBytes
                        + " 字节(生成命令:openssl rand -base64 " + expectedBytes + ")");
            }
        });
        if (!missing.isEmpty() || !invalid.isEmpty()) {
            StringBuilder msg = new StringBuilder("CAS 生产配置校验失败:");
            if (!missing.isEmpty()) {
                msg.append("\n缺失或为空(").append(missing.size()).append(" 项):\n  - ")
                        .append(String.join("\n  - ", missing));
            }
            if (!invalid.isEmpty()) {
                msg.append("\n密钥长度/格式错误(").append(invalid.size()).append(" 项):\n  - ")
                        .append(String.join("\n  - ", invalid));
            }
            msg.append("\n密钥长度错误会导致 CAS 静默回退随机 key —— TGC 解不开、SLO 失效。")
                    .append("\n请参考 spring-boot4-samples-cas-server/README.md 的\"生产部署\"章节。");
            throw new IllegalStateException(msg.toString());
        }
    }
}
