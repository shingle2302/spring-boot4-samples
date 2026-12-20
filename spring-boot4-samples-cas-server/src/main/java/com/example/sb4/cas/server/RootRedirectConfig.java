package com.example.sb4.cas.server;

import jakarta.servlet.ServletException;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ValveBase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;

import java.io.IOException;

/**
 * 根路径 "{@code /}" 重定向到 CAS 登录页(如 {@code /cas/login})。
 *
 * <p>本应用 {@code server.servlet.context-path=/cas},DispatcherServlet 只处理 {@code /cas/*},
 * 访问服务器根路径 {@code /} 时请求根本到不了 Spring MVC,由 Tomcat 直接返回 404。
 * 因此不能用 {@code @Controller} 处理,改为注册 Tomcat <b>Engine 级 Valve</b>
 * (在 Host/Context 路由之前执行):只拦截 {@code /} 并 302 到登录页,其余请求原样放行。</p>
 *
 * <p>注册方式:CAS 的 {@code CasWebApplication} 只扫描 {@code org.apereo.cas.web} 包,
 * 本包不在其组件扫描范围,故经 {@code AutoConfiguration.imports} 以自动配置注册。</p>
 */
@AutoConfiguration
public class RootRedirectConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> rootToLoginRedirect(
            @Value("${server.servlet.context-path:}") String contextPath) {
        String loginPath = contextPath + "/login";
        return factory -> factory.addEngineValves(new ValveBase() {
            @Override
            public void invoke(Request request, Response response) throws IOException, ServletException {
                if ("/".equals(request.getRequestURI())) {
                    response.sendRedirect(loginPath);
                    return;
                }
                getNext().invoke(request, response);
            }
        });
    }
}
