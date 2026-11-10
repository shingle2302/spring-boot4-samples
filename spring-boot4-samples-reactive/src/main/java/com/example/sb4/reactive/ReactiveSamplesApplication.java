package com.example.sb4.reactive;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 生产实践:响应式栈单应用三合一(HTTP 层 WebFlux / 数据层 R2DBC / 推送层 WebSocket)。
 *
 * <p>与 core 模块的Servlet 示例差异一览:
 * <ul>
 *   <li>服务器是 reactor-netty(event loop 线程),没有虚拟线程/线程池参数问题</li>
 *   <li>数据层 R2DBC:H2 内存库 + schema.sql 初始化,端到端非阻塞(全链路不 .block())</li>
 *   <li>推送层 WebSocket:响应式 {@code WebSocketHandler}(echo + 定时推流),
 *       用框架标准的 SimpleUrlHandlerMapping 注册</li>
 * </ul>
 * 安全(无 SecurityFilterChain)刻意不引入:本模块专注讲响应式栈本身。
 */
@SpringBootApplication
public class ReactiveSamplesApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReactiveSamplesApplication.class, args);
    }
}
