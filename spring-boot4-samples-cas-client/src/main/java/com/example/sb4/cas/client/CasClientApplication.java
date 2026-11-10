package com.example.sb4.cas.client;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 生产实践:Apereo CAS 客户端(spring-security-cas 接入官方 CAS 8 服务端)。
 *
 * <p>整体形态与 oauth2 模块相似:一个受保护首页 + 一条代理票据链。安全装配见
 * {@link com.example.sb4.cas.client.config.CasSecurityConfig},拓扑与启动说明见模块 README。
 */
@SpringBootApplication
public class CasClientApplication {

    public static void main(String[] args) {
        SpringApplication.run(CasClientApplication.class, args);
    }
}
