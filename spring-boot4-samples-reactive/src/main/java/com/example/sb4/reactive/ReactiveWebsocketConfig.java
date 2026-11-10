package com.example.sb4.reactive;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;
import org.springframework.web.reactive.handler.SimpleUrlHandlerMapping;
import org.springframework.web.reactive.socket.server.support.WebSocketHandlerAdapter;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 生产实践:响应式 WebSocket —— echo + 服务端定时推流。
 *
 * <p>注册路径用框架标准三件套:{@code WebSocketHandler} +
 * {@code SimpleUrlHandlerMapping} + {@code WebSocketHandlerAdapter}
 * (reactor-netty 的握手升级策略由 spring-webflux 直接感知,无需额外 Boot 模块)。
 *
 * <p>数据走向:入站 {@code Flux<WebSocketMessage>},出站 {@code Flux<WebSocketMessage>}
 * —— 组合即为推送流,无回调式 Listener。
 *
 * <p>验证:ws://localhost:8083/reactive/ws 发 "hello" → 回显 "HELLO"(同时有每秒 tick 推流)。
 */
@Configuration(proxyBeanMethods = false)
public class ReactiveWebsocketConfig {

    @Bean
    WebSocketHandlerAdapter webSocketHandlerAdapter() {
        // 把 DispatcherHandler 与 WebSocket 升级请求桥接起来
        return new WebSocketHandlerAdapter();
    }

    @Bean
    SimpleUrlHandlerMapping webSocketMapping(EchoAndTickerHandler handler) {
        SimpleUrlHandlerMapping mapping = new SimpleUrlHandlerMapping(Map.of("/reactive/ws", handler), -2);
        // order 必须排在 @RequestMappingHandlerMapping 之前,否则路径被当成普通 HTTP 请求
        return mapping;
    }

    @Bean
    EchoAndTickerHandler echoAndTickerHandler() {
        return new EchoAndTickerHandler();
    }

    /** echo(入站消息大写回显)+ 定时器推流(每秒一条 tick 计数)。 */
    static class EchoAndTickerHandler implements WebSocketHandler {

        private final AtomicLong ticks = new AtomicLong();

        @Override
        public Mono<Void> handle(WebSocketSession session) {
            // 入站流只订阅不回推:echo 合并进出站流
            Flux<WebSocketMessage> echo = session.receive()
                    .map(message -> session.textMessage(message.getPayloadAsText().toUpperCase() + " (echo)"));

            Flux<WebSocketMessage> ticker = Flux.interval(Duration.ofSeconds(1))
                    .take(60) // 有界流:连接空闲 60s 后自然结束,不产生泄漏
                    .map(i -> session.textMessage("tick-" + ticks.incrementAndGet()));

            return session.send(echo.mergeWith(ticker));
        }
    }
}
