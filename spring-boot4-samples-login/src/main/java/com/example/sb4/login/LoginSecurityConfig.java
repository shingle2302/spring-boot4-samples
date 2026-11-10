package com.example.sb4.login;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

import static org.springframework.security.config.Customizer.withDefaults;

/**
 * 生产实践:NoSSO(本地表单)与 SSO(OIDC)并存的登录链。
 *
 * <ul>
 *   <li>formLogin():登录状态来自本地 UserDetailsService(admin),即"noSSO"路线</li>
 *   <li>oauth2Login():跳到内嵌授权服务器走授权码,回来建立会话,即 SSO 路线;
 *       默认登录页同时显示两种入口</li>
 *   <li>CSRF 保持开启(表单要带 token,与其余模块的 STATELESS+关 CSRF 恰好对比:
 *       会话型应用必须开 CSRF)</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class LoginSecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // 有会话(表单/SSO 都要落 session),CSRF 因此保持开启
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/error").authenticated()
                        .anyRequest().permitAll())

                // NoSSO:本地账号表单登录(默认 /login)
                .formLogin(withDefaults())

                // SSO:OIDC 授权码登录,issuer 是 oauth2-server 模块(见 application.yml)
                .oauth2Login(withDefaults())

                .logout(logout -> logout.logoutUrl("/logout").logoutSuccessUrl("/login?logout"));

        return http.build();
    }

    /** 生产接数据库/IdP;这里内存演示。密码 BCrypt 存储。 */
    @Bean
    UserDetailsService localUsers(PasswordEncoder encoder) {
        return new InMemoryUserDetailsManager(
                User.builder()
                        .username("admin")
                        .password(encoder.encode("Sb4Demo!2028"))
                        .roles("ADMIN")
                        .build());
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
