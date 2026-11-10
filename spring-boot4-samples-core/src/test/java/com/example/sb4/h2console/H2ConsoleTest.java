package com.example.sb4.h2console;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 新特性⑯:H2 Console 独立模块(spring-boot-h2console)验证。
 *
 * <p>Boot 3 里 H2 控制台混在 autoconfigure 大包里,jar 在就生效;
 * Boot 4 拆分后必须显式引入 {@code spring-boot-h2console} 模块
 * 并设置 {@code spring.h2.console.enabled=true},否则控制台静默不加载。
 * 本测试经真实内嵌 Tomcat 访问 /h2-console(默认路径)。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.grpc.server.enabled=false",
                "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureTestRestTemplate
class H2ConsoleTest {

    @Autowired
    private TestRestTemplate rest;

    @Test
    void h2ConsoleServletRegistered() {
        ResponseEntity<String> response = rest.getForEntity("/h2-console", String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody() != null
                        && response.getBody().contains("H2 Console"),
                "H2 Console 页面应正常返回:" +
                        (response.getBody() == null ? "(空)" : response.getBody().charAt(0)));
    }
}
