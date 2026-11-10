package com.example.sb4.vthreads;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 新特性⑮:虚拟线程配置化支持({@code spring.threads.virtual.enabled=true})。
 *
 * <p>Boot 3.2 起引入该属性,Boot 4 更进一步:
 * <ul>
 *   <li>默认工厂改为 JDK HttpClient(RestClient 等)后,HTTP 客户端请求在
 *       虚拟线程上运行,天然与阻塞 IO 兼容</li>
 *   <li>内嵌 Tomcat 请求处理、任务执行器(@Async/@Scheduled 等)、阻塞式
 *       JdbcTemplate/JMS/RPC 全部平滑切换到虚拟线程,业务代码零改动</li>
 *   <li>基线为 Java 21(本示例),Loom 已 GA,无需 --enable-preview</li>
 * </ul>
 *
 * <p>验证(注意:servlet 请求会跑在虚拟线程上,isVirtual=true):
 * <pre>
 * curl http://localhost:8080/vthreads/info
 * </pre>
 */
@RestController
public class VirtualThreadController {

    @GetMapping("/vthreads/info")
    public Map<String, Object> info() {
        Thread current = Thread.currentThread();
        return Map.of(
                "feature", "spring.threads.virtual.enabled=true 的请求处理线程",
                "threadName", current.getName(),
                "isVirtual", current.isVirtual(),
                "threadClass", current.getClass().getSimpleName());
    }
}
