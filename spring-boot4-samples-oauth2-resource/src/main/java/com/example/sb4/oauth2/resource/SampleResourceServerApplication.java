package com.example.sb4.oauth2.resource;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 生产实践:JWT Resource Server(资源服务器)。
 *
 * <p>和 oauth2-server 模块配套食用:授权服务器(端口 9000)签发 JWT,
 * 本应用只做三件事 —— 验签、映射 scope → 权限、按权限放行,
 * 与"谁来登录"完全解耦,这是资源服务器模式在生产里最重要的形态。
 *
 * <p>运行前提:先启动 oauth2-server 模块(issuer/jwk 发现依赖它);
 * 测试为了确定性改用本地生成密钥对 + JDK stub 的 token 端点(见测试代码)。
 */
@SpringBootApplication
public class SampleResourceServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(SampleResourceServerApplication.class, args);
    }
}
