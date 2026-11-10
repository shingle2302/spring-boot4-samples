package com.example.sb4.rpc;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import java.util.Map;

/**
 * 使用方视角:直接注入 {@link TodoApiClient} 并像本地方法一样调用。
 */
@RestController
public class RpcDemoController {

    private final TodoApiClient todoApiClient;

    public RpcDemoController(TodoApiClient todoApiClient) {
        this.todoApiClient = todoApiClient;
    }

    /**
     * curl 'http://localhost:8080/rpc/todo?id=1'
     */
    @GetMapping("/rpc/todo")
    public Map<String, Object> callRemote(@RequestParam(defaultValue = "1") Long id) {
        try {
            return Map.of(
                    "模式", "声明式 HTTP Service 客户端(@HttpExchange)",
                    "远程结果", todoApiClient.findById(id));
        }
        catch (RestClientException ex) {
            return Map.of(
                    "模式", "声明式 HTTP Service 客户端(@HttpExchange)",
                    "错误", "远程服务不可达(jsonplaceholder 需要外网): " + ex.getMessage());
        }
    }
}
