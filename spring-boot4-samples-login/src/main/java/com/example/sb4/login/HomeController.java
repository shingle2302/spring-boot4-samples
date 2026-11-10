package com.example.sb4.login;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 生产实践:登录后的首页 —— 标注当前登录态是本地账号(NoSSO)还是 SSO。
 */
@Controller
public class HomeController {

    @GetMapping("/")
    public String index(Authentication authentication, Model model) {
        model.addAttribute("name", authentication.getName());
        model.addAttribute("viaSso", authentication instanceof OAuth2AuthenticationToken);
        if (authentication instanceof OAuth2AuthenticationToken token) {
            model.addAttribute("claims", token.getPrincipal().getAttributes());
        }
        model.addAttribute("authorities", authentication.getAuthorities());
        return "index";
    }
}
