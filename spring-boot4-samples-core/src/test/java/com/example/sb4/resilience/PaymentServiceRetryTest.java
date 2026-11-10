package com.example.sb4.resilience;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * 验证⑤:框架级重试,第一次成功 call 共调用 3 次(1 次原始 + 2 次重试)。
 */
@SpringBootTest(
        // 同上:测试环境禁用 gRPC 服务器,并排除 Artemis/JMS 自动配置
        properties = {
                "spring.grpc.server.enabled=false",
                "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
class PaymentServiceRetryTest {

    private final PaymentService paymentService;

    PaymentServiceRetryTest(@Autowired PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Test
    void retriedUntilSuccess() {
        paymentService.reset("test-order-1");
        PaymentService.ChargeResult result = paymentService.charge("test-order-1");
        // 第一次成功调用 ≈ 1 次原始调用 + 2 次重试 = 3 次
        assertEquals(3, result.attempts());
    }

    @Test
    void flakyTypeIsTheConfiguredRetryCause() {
        paymentService.reset("test-order-2");
        try {
            paymentService.charge("test-order-2");
        }
        catch (RuntimeException ex) {
            PaymentService.FlakyPaymentException flaky = assertInstanceOf(
                    PaymentService.FlakyPaymentException.class, ex);
            assertEquals("第 1 次调用支付通道失败: test-order-2", flaky.getMessage());
        }
    }
}
