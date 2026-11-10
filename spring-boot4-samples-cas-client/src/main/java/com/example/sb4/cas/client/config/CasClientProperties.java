package com.example.sb4.cas.client.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * CAS 客户端拓扑配置(见 application.yml 的 demo.cas.*;可用环境变量覆盖)。
 *
 * <p>四个派生地址与 CAS 协议契约一一对应:
 * <ul>
 *   <li>{@link #serviceUrl()}:浏览器登录回跳(service=),必须与 CAS 服务注册表正则匹配</li>
 *   <li>{@link #pgtCallbackUrl()}:代理回调(pgtUrl=),CAS 动态回调回收 PGT</li>
 *   <li>{@link #proxyTargetService()}:链 B 校验 PT 时声称的 service,取 PT 时必须严格一致</li>
 *   <li>{@link #serverLogoutUrl()}:本地登出后跳转的 CAS 登出页</li>
 * </ul>
 */
@ConfigurationProperties("demo.cas")
public record CasClientProperties(String serverUrlPrefix, String serverLogoutUrl, String appBaseUrl) {

    /** 浏览器链的 service(ST 验证与登录回跳用)。 */
    public String serviceUrl() {
        return appBaseUrl + "/login/cas";
    }

    /** PGT 动态回调地址(CSA 服务端取到用户会话后回调本地址登记 PGT)。 */
    public String pgtCallbackUrl() {
        return appBaseUrl + "/callback.pgt";
    }

    /** 链 B(/proxy-api/echo)固定 service:申请 PT 与校验 PT 必须逐字符一致。 */
    public String proxyTargetService() {
        return appBaseUrl + "/proxy-api/echo";
    }
}
