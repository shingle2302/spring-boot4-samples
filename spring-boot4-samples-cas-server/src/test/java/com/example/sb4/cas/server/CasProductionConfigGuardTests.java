package com.example.sb4.cas.server;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产配置守卫单元测试:纯环境校验逻辑,不启动 CAS(无需 JDK 25、无端口占用)。
 */
class CasProductionConfigGuardTests {

    private final CasProductionConfigGuard guard = new CasProductionConfigGuard();

    @Test
    void demoProfileDoesNotValidate() {
        MockEnvironment env = new MockEnvironment(); // 无 active profile(演示默认)
        assertDoesNotThrow(() -> guard.postProcessEnvironment(env, new SpringApplication()));
    }

    @Test
    void productionProfileWithMissingEnvFailsFastWithFriendlyMessage() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("production");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> guard.postProcessEnvironment(env, new SpringApplication()));

        assertTrue(ex.getMessage().contains("生产配置校验失败"));
        assertTrue(ex.getMessage().contains("CAS_TLS_KEY_STORE"));
        assertTrue(ex.getMessage().contains("CAS_AUTHN_DB_URL"));
        assertTrue(ex.getMessage().contains("CAS_TICKET_DB_URL"));
    }

    @Test
    void productionProfileWithAllEnvSetPasses() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("production");
        setAllRequired(env);
        assertDoesNotThrow(() -> guard.postProcessEnvironment(env, new SpringApplication()));
    }

    @Test
    void productionProfileWithBlankValueFailsFast() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("production");
        setAllRequired(env);
        env.setProperty("CAS_TGC_SIGNING_KEY", "   "); // 空白仍视为缺失

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> guard.postProcessEnvironment(env, new SpringApplication()));
        assertTrue(ex.getMessage().contains("CAS_TGC_SIGNING_KEY"));
    }

    @Test
    void wrongKeyLengthFailsFast() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("production");
        setAllRequired(env);
        // 16B 密钥错放到要求 64B 的 TGC 加密位
        env.setProperty("CAS_TGC_ENCRYPTION_KEY", KEY_16);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> guard.postProcessEnvironment(env, new SpringApplication()));
        assertTrue(ex.getMessage().contains("密钥长度/格式错误"));
        assertTrue(ex.getMessage().contains("应为 64 字节"));
        assertTrue(ex.getMessage().contains("openssl rand -base64 64"));
    }

    @Test
    void nonBase64KeyFailsFast() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("production");
        setAllRequired(env);
        env.setProperty("CAS_WEBFLOW_ENCRYPTION_KEY", "not-base64!!!");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> guard.postProcessEnvironment(env, new SpringApplication()));
        assertTrue(ex.getMessage().contains("不是合法 Base64"));
    }

    // 正确长度:16B / 64B(对应 openssl rand -base64 16 / 64)
    private static final String KEY_16 = "485QeaT9S1lKhDpAnW/g+Q==";
    private static final String KEY_64 = "Stfjn6C565OwaPXFF1T1wZ7jKioLRpZoqQnaOqCQijPHDuoYHV4X72zPTc58ffOvBHEGvVbIIzqAmRFnMJLeMg==";

    private static void setAllRequired(MockEnvironment env) {
        env.setProperty("CAS_TLS_KEY_STORE", "/etc/cas/cas.p12");
        env.setProperty("CAS_TLS_KEY_STORE_PASSWORD", "changeit");
        env.setProperty("CAS_SERVICE_REGISTRY_DIR", "/etc/cas/services");
        env.setProperty("CAS_AUTHN_DB_URL", "jdbc:postgresql://db:5432/cas");
        env.setProperty("CAS_AUTHN_DB_USER", "cas");
        env.setProperty("CAS_AUTHN_DB_PASSWORD", "secret");
        env.setProperty("CAS_TICKET_DB_URL", "jdbc:postgresql://db:5432/cas_tickets");
        env.setProperty("CAS_TICKET_DB_USER", "cas");
        env.setProperty("CAS_TICKET_DB_PASSWORD", "secret");
        env.setProperty("CAS_TGC_ENCRYPTION_KEY", KEY_64);
        env.setProperty("CAS_TGC_SIGNING_KEY", KEY_64);
        env.setProperty("CAS_WEBFLOW_ENCRYPTION_KEY", KEY_16);
        env.setProperty("CAS_WEBFLOW_SIGNING_KEY", KEY_64);
        env.setProperty("CAS_TICKET_CRYPTO_ENCRYPTION_KEY", KEY_16);
        env.setProperty("CAS_TICKET_CRYPTO_SIGNING_KEY", KEY_64);
    }
}
