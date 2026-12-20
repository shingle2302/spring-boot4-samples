package com.example.sb4.it;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * 跨模块联调专用的"浏览器替身":JDK HttpClient + 手动重定向 + 按端点隔离的会话 jar。
 *
 * <p>SSO 登录跨 login(8081)与授权服务器(9000)两个应用,同名 JSESSIONID
 * 属于不同会话,必须按 host:port 分别保存(真正的浏览器也是这样做的)。
 * 重定向全部关掉,每一跳都由测试显式发起 —— 授权码链路的两个应用间跳转
 * 才能逐 hops 断言。
 */
final class ItHttp {

    /** 每一跳的响应:绝对化的 Location 已解析,避免调用处再做 baseUrl 拼接。 */
    record Resp(int status, String location, String body) {
    }

    /**
     * 联调专用客户端:CAS 演示服务端用自签证书(HTTPS),默认信任库不认,故注入信任所有证书的
     * SSLContext(仅限测试代码,生产不可用)。其余 http 联调应用不受影响。
     */
    private static final HttpClient CLIENT = buildTrustAllClient();

    private static HttpClient buildTrustAllClient() {
        try {
            TrustManager[] trustAll = {new X509TrustManager() {
                public void checkClientTrusted(X509Certificate[] chain, String authType) { }
                public void checkServerTrusted(X509Certificate[] chain, String authType) { }
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            }};
            SSLContext ssl = SSLContext.getInstance("TLS");
            ssl.init(null, trustAll, new SecureRandom());
            return HttpClient.newBuilder().sslContext(ssl).build();
        } catch (Exception e) {
            throw new IllegalStateException("无法构造信任自签证书的联调 HttpClient", e);
        }
    }

    /** 会话 jar:host:port → (cookie 名 → 值)。TreeMap 让 Cookie 头序稳定。 */
    private final Map<String, Map<String, String>> jar = new TreeMap<>();

    Resp get(String url) throws Exception {
        return call(HttpRequest.newBuilder(URI.create(url)).GET());
    }

    Resp postForm(String url, String form) throws Exception {
        return call(HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    Resp delete(String url) throws Exception {
        return call(HttpRequest.newBuilder(URI.create(url)).DELETE());
    }

    private Resp call(HttpRequest.Builder builder) throws Exception {
        URI url = URI.create(builder.build().uri().toString());
        String hostPort = url.getAuthority();

        // 像真浏览器一样声明可接收 HTML:SAS 的 formLogin 入口点
        // (MediaTypeRequestMatcher)只对带 text/html 的请求做 302 重定向,
        // 否则 Authorize 端点直接给 401
        builder.header("Accept", "text/html, application/xhtml+xml, application/json;charset=UTF-8");

        String cookie = jar.getOrDefault(hostPort, Map.of()).entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .reduce((a, b) -> a + "; " + b)
                .orElse(null);
        if (cookie != null) {
            builder.header("Cookie", cookie);
        }

        HttpResponse<String> resp = CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        var headers = resp.headers();

        // 学习 set-cookie(同名覆盖),注意按端点隔离
        for (String setCookie : headers.allValues("set-cookie")) {
            String pair = setCookie.split(";", 2)[0]; // name=value,属性丢弃
            String name = pair.substring(0, pair.indexOf('='));
            String value = pair.substring(pair.indexOf('=') + 1);
            jar.computeIfAbsent(hostPort, k -> new LinkedHashMap<>()).put(name, value);
        }

        String location = headers.firstValue("location")
                .map(l -> url.resolve(l).toString()) // 相对 Location 统一转绝对,SSO 跨应用跳转需要
                .orElse(null);
        return new Resp(resp.statusCode(), location, resp.body());
    }
}
