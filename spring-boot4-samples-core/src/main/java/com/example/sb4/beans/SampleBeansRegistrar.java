package com.example.sb4.beans;

import java.time.Clock;
import java.time.Instant;

import org.springframework.beans.factory.BeanRegistrar;
import org.springframework.beans.factory.BeanRegistry;
import org.springframework.core.env.Environment;

/**
 * 新特性⑦:Spring Framework 7 新增的 {@link BeanRegistrar}。
 *
 * <p>Boot 3 时代程序化注册要么用手写 BeanDefinitionRegistryPostProcessor,
 * 要么用 @Bean 方法,都很啰嗦;Framework 7 提供了轻量的 BeanRegistrar 接口:
 * 只需实现 {@link #register(BeanRegistry, Environment)},
 * 并通过 {@code @Import} 或组件扫描挂到上下文里(SampleApplication 上做了 @Import)。
 */
public class SampleBeansRegistrar implements BeanRegistrar {

    @Override
    public void register(BeanRegistry registry, Environment env) {
        // 无名字:由框架自动生成名字
        registry.registerBean(Clock.class,
                spec -> spec.supplier(ctx -> Clock.systemUTC()));

        // 指定名字 + 惰性初始化
        registry.registerBean("appStartedAt", Instant.class,
                spec -> spec.supplier(ctx -> Instant.now()).lazyInit());

        // 同一个接口里也能按 profile 环境决定要不要注册
        if (env.acceptsProfiles("demo")) {
            registry.registerBean("dummyBean", String.class,
                    spec -> spec.supplier(ctx -> "demo"));
        }
    }
}
