package com.example.sb4.validation;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 生产实践㉒:入参校验 —— 信任边界上的第一道防线。
 *
 * <p>要点:
 * <ul>
 *   <li>POST body 由 Jackson 3 绑定成 record,再由 Jakarta Validation 3.1(Boot 4 基线)
 *       校验,@Valid 一行开启</li>
 *   <li>校验失败返回<b>面向客户端</b>的 JSON(带字段错误明细),而不是框架默认的
 *       堆栈/HTML —— 把异常细节透给外部同样属于安全问题</li>
 * </ul>
 *
 * <p>验证:
 * <pre>
 * curl -X POST http://localhost:8080/validation/orders -H 'Content-Type: application/json' \
 *      -d '{"sku":"sku-1","quantity":2,"channelTick":7}'    # 200:合法,返回订单号
 * curl -X POST http://localhost:8080/validation/orders -H 'Content-Type: application/json' \
 *      -d '{"sku":"不可用","quantity":0}'                    # 400:sku 不合规 + quantity 必须为正
 * </pre>
 */
@RestController
public class ValidationDemoController {

    @PostMapping("/validation/orders")
    public Map<String, Object> create(@Valid @RequestBody CreateOrderRequest request) {
        return Map.<String, Object>of(
                "orderId", "ORD-" + UUID.randomUUID().toString().substring(0, 8),
                "received", request.toString());
    }

    @GetMapping("/validation/rules")
    public Map<String, Object> rules() {
        return Map.of(
                "feature", "Jakarta Validation 3.1(@Valid + record 字段注解)",
                "fail-fast", "400 + 字段级明细,不暴露堆栈信息");
    }

    /** 把校验失败翻译成客户端友好的 JSON(字段名 -> 原因),统一出口。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> onValidationFailure(MethodArgumentNotValidException ex) {
        List<Map<String, String>> errors = ex.getBindingResult().getAllErrors().stream()
                .map(error -> (error instanceof FieldError fe)
                        ? Map.of("field", fe.getField(),
                                "message", fe.getDefaultMessage() == null ? "" : fe.getDefaultMessage())
                        : Map.of("message", error.getDefaultMessage() == null ? "" : error.getDefaultMessage()))
                .collect(Collectors.toList());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of(
                        "type", "validation-failed",
                        "errors", errors));
    }
}
