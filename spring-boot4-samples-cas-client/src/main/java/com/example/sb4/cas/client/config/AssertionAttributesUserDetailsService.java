package com.example.sb4.cas.client.config;

import org.apereo.cas.client.authentication.AttributePrincipal;
import org.springframework.security.cas.authentication.CasAssertionAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.AuthenticationUserDetailsService;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.ArrayList;

/**
 * 把 CAS 断言(登录成功后服务端释放的属性)落成 Security 的 {@link UserDetails}。
 *
 * <p>授权规则:基础角色 ROLE_USER;断言里带 "ROLE_" 语义的 roles 属性一并映射为
 * 附加角色(示例数据库的 employee 账号演示扩展)。注意 cas-client 4.1.1 的
 * {@code CasAssertionAuthenticationToken.getAssertion().getAttributes()} 为空 map,
 * 释放属性实际挂在 {@code assertion.getPrincipal().getAttributes()}(AttributePrincipal)
 * 上 —— 生产中此处是"CAS 属性 → 应用角色"的映射点,按用户组/属性灵活调整。
 */
public class AssertionAttributesUserDetailsService
        implements AuthenticationUserDetailsService<CasAssertionAuthenticationToken> {

    @Override
    public UserDetails loadUserDetails(CasAssertionAuthenticationToken token) throws UsernameNotFoundException {
        var principal = token.getAssertion().getPrincipal();
        var authorities = new ArrayList<SimpleGrantedAuthority>();
        authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
        Object roles = principal instanceof AttributePrincipal ap
                ? ap.getAttributes().get("roles")
                : null;
        if (roles != null) {
            for (Object role : roles instanceof java.util.Collection<?> c ? c : java.util.List.of(roles)) {
                authorities.add(new SimpleGrantedAuthority(String.valueOf(role)));
            }
        }
        return new User(principal.getName(), "N/A", authorities);
    }
}
