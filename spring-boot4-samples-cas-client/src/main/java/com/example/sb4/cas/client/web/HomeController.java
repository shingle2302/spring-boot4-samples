package com.example.sb4.cas.client.web;

import com.example.sb4.cas.client.config.CasClientProperties;
import org.apereo.cas.client.authentication.AttributePrincipal;
import org.springframework.security.cas.authentication.CasAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 生产实践演示首页:
 *
 * <ul>
 *   <li>显示 CAS 登录身份(断言 principal)与释放的属性表(attribute release 产物)</li>
 *   <li>"调用下游服务"(代理票据 PT):本控制器以 {@link AttributePrincipal#getProxyTicketFor}
 *       申请 PT(回 PGT),随后以 RestClient 携 PT 调回本应用受保护代理端点 /proxy-api/echo,
 *       即"代理链"在单机上的完整闭环 —— 生产中可换成任何同样注册进 CAS 的下游服务</li>
 *   <li>登出:走 POST /logout 本地登出,成功后跳 CAS 登出页完成真正的 SSO 登出</li>
 * </ul>
 */
@Controller
public class HomeController {

    private final CasClientProperties props;

    private final RestClient http;

    public HomeController(CasClientProperties props, RestClient.Builder builder) {
        this.props = props;
        this.http = builder.build();
    }

    @GetMapping("/")
    public String index(Authentication auth, Model model) {
        model.addAttribute("principal", auth.getName());
        model.addAttribute("authType", auth.getClass().getSimpleName());
        model.addAttribute("authorities", auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).toList());
        model.addAttribute("proxyTargetService", props.proxyTargetService());
        if (auth instanceof CasAuthenticationToken cas) {
            model.addAttribute("attributes", attributesOf(cas));
            model.addAttribute("proxyCapable",
                    cas.getAssertion().getPrincipal() instanceof AttributePrincipal);
        } else {
            model.addAttribute("attributes", java.util.Map.of());
            model.addAttribute("proxyCapable", false);
        }
        // 踩坑:it 联调时 cas-client 与 login 两模块同 JVM(surefire 扁平 classpath),
        // 模板名必须跨模块唯一 —— login 用 "index",此处用 "cas-home"(生产多 jar 部署同理)
        return "cas-home";
    }

    /**
     * 释放属性一览:优先断言 principal 携带的属性(cas-client 4.x 的断言级 map 恒为空)。
     * 断言里的属性经 XML 解析重建后按 key 排序(username 会落到最后),这里统一把 username 提到第一行。
     */
    private static Map<String, Object> attributesOf(CasAuthenticationToken cas) {
        Map<String, Object> source = cas.getAssertion().getPrincipal() instanceof AttributePrincipal ap
                && !ap.getAttributes().isEmpty()
                ? ap.getAttributes()
                : cas.getAssertion().getAttributes();
        if (source == null || source.size() < 2 || !source.containsKey("username")) {
            return source == null ? Map.of() : source;
        }
        Map<String, Object> ordered = new LinkedHashMap<>();
        ordered.put("username", source.get("username"));
        source.forEach((k, v) -> {
            if (!"username".equals(k)) {
                ordered.put(k, v);
            }
        });
        return ordered;
    }

    /**
     * PT 演示:用当前用户的 PGT 申请访问 /proxy-api/echo 的代理票据,再真的调一次。
     * 返回页面上展示"PT(脱敏前缀)+ 下游应答"。
     */
    @PostMapping("/pt-call")
    public String ptCall(Authentication auth, Model model) {
        if (!(auth instanceof CasAuthenticationToken cas)
                || !(cas.getAssertion().getPrincipal() instanceof AttributePrincipal principal)) {
            model.addAttribute("ptError", "当前会话没有可用的 PGT:PT 演示需要经由 CAS 的浏览器 SSO 登录。");
            return index(auth, model);
        }
        String pt = principal.getProxyTicketFor(props.proxyTargetService());
        if (pt == null) {
            model.addAttribute("ptError", "未能取得代理票据(PGT 回调 /callback.pgt 未完成或 PGT 已过期)。");
            return index(auth, model);
        }
        model.addAttribute("pt", pt.substring(0, Math.min(12, pt.length())) + "…");
        // 仅演示联调用途:页面可见文字仍脱敏,完整 PT 只放进 data-pt 供 Postman 自动串联校验,生产勿照搬暴露票据
        model.addAttribute("ptToken", pt);
        String url = props.appBaseUrl() + "/proxy-api/echo?ticket="
                + URLEncoder.encode(pt, StandardCharsets.UTF_8);
        try {
            String body = http.get().uri(url).retrieve().body(String.class);
            model.addAttribute("ptResult", body);
        } catch (Exception ex) {
            model.addAttribute("ptError", "代理出站调用失败:" + ex.getMessage());
        }
        return index(auth, model);
    }
}
