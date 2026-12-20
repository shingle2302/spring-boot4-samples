package com.example.sb4.cas.server;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.apereo.cas.authentication.DefaultAuthentication;
import org.apereo.cas.util.serialization.JacksonObjectMapperCustomizer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.cfg.MapperBuilder;

/**
 * REST 认证源与 JDBC 认证源共存时的票据序列化兜底。
 *
 * <p>多认证源回退链(cas.authn.policy.any.enabled=true)下,成功的认证结果里仍会保留
 * 前面未命中处理器的失败记录(如 JDBC 的 EmptyResultDataAccessException、REST 的 404)。
 * JPA 票据注册表把 TGT 序列化为 JSON 存库时,会把失败异常的完整堆栈/cause 链写进
 * {@code BODY VARCHAR(32000)}:轻则字段超长入库失败,重则异常 cause 自引用导致 500。
 * 票据本身不需要失败记录,这里通过 MixIn 在序列化/反序列化时忽略 {@code failures} 字段。</p>
 *
 * <p>注册方式同 {@link RootRedirectConfig}:经 {@code AutoConfiguration.imports} 装配。</p>
 */
@AutoConfiguration
public class RestSupportConfig {

    @Bean
    public JacksonObjectMapperCustomizer ignoreAuthenticationFailuresForTicketSerialization() {
        return new JacksonObjectMapperCustomizer() {
            @Override
            public MapperBuilder<?, ?> customize(MapperBuilder<?, ?> mapperBuilder) {
                return mapperBuilder.addMixIn(DefaultAuthentication.class, IgnoreFailuresMixin.class);
            }
        };
    }

    @JsonIgnoreProperties({"failures"})
    abstract static class IgnoreFailuresMixin {
    }
}
