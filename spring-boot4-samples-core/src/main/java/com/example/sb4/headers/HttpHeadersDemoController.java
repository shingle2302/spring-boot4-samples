package com.example.sb4.headers;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 新特性⑬:HttpHeaders API 重写(Framework 7)。
 *
 * <p>8 年来 HttpHeaders 第一次整体重写实现:不再是"包一层 MultiValueMap",
 * 提供 {@code EMPTY} 常量、{@code copyOf} 拷贝工厂、{@code getOrEmpty}/
 * {@code getOrDefault} 等更一致的访问 API,大小写不敏感行为统一。
 *
 * <p>验证:
 * <pre>
 * curl -H 'X-Trace-Id: 42' -H 'x-custom: a' http://localhost:8080/headers/echo
 * </pre>
 */
@RestController
public class HttpHeadersDemoController {

    @GetMapping("/headers/echo")
    public Map<String, Object> echo(@RequestHeader HttpHeaders headers) {
        // copyOf:得到独立副本(Framework 7 新增工厂方法)
        HttpHeaders snapshot = HttpHeaders.copyOf(headers);

        // 大小写不敏感读取 + getOrEmpty(不抛异常,拿不到给空列表)
        return Map.of(
                "feature", "Framework 7 重写的 HttpHeaders(EMPTY/copyOf/getOrEmpty)",
                "traceId", String.join(",", snapshot.getOrEmpty("x-trace-id")),
                "contentType", String.join(",", snapshot.getOrEmpty(HttpHeaders.CONTENT_TYPE)),
                "headerCount", snapshot.size() + "",
                "isEmpty", snapshot.isEmpty() + "");
    }
}
