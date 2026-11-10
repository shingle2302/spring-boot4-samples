package com.example.sb4.login;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 生产实践:双模式登录(与其他模块对比阅读)。
 *
 * <p>一条 SecurityFilterChain 同时配 {@code formLogin()}(本地表单,NoSSO 路线)
 * 与 {@code oauth2Login()}(OIDC 授权码,SSO 路线,issuer 是 oauth2-server 模块的
 * 内嵌授权服务器):Spring Security 的默认登录页会同时呈现"用户名/密码表单"
 * 与"SSO 登录入口",真实业务常用这种渐进迁移形态(存量账号 + 新 SSO 并行)。
 *
 * <p>无头运行:测试不依赖授权服务器(provider 端点显式写出),SSO 真链路
 * 见模块 README 的"双应用联调"。
 */
@SpringBootApplication
public class LoginSamplesApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoginSamplesApplication.class, args);
    }
}
