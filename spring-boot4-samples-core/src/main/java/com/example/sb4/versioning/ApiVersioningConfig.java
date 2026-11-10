package com.example.sb4.versioning;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Boot 4 有两种启用 API 版本化的方式,任选其一即可:
 * <ol>
 *   <li>属性方式:application.yml 里 spring.mvc.apiversion.*(本项目注释保留)</li>
 *   <li>代码方式:实现 {@link WebMvcConfigurer#configureApiVersioning}(此处演示)</li>
 * </ol>
 */
@Configuration(proxyBeanMethods = false)
public class ApiVersioningConfig implements WebMvcConfigurer {

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer
                .useQueryParam("api-version")   // 也可换成 useRequestHeader / useMediaTypeParameter / usePathSegment
                .addSupportedVersions("1.0", "2.0")
                .detectSupportedVersions(true)  // 再从 @GetMapping(version = ...) 自动补充
                .setVersionRequired(false);     // 未带版本号不强制 400
    }
}
