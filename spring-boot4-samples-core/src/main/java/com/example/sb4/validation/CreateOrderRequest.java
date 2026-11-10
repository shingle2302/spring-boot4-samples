package com.example.sb4.validation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * 生产实践㉒:JSpecify + Jakarta Validation 双注解的入参契约(record 是Jackson 3 的
 * 一等公民;Jakarta Validation 3.1 是 Boot 4 / Jakarta EE 11 的校验基线)。
 *
 * <p>校验声明<em>绑定在数据模型上</em>:同一模型无论从 HTTP、gRPC 还是定时任务进来,
 * 契约都一致 —— 这比在 Controller 里散落 if 检查更符合生产实践。
 */
public record CreateOrderRequest(

        @NotBlank(message = "sku 不能为空,格式 sku-xxxx 或 sku-checkout")
        @Pattern(regexp = "sku-[0-9a-z\\-]+", message = "sku 必须填写 sku-[0-9a-z-]+ 格式")
        String sku,

        @Positive(message = "quantity 必须为正数")
        @Max(value = 999, message = "quantity 最多 999")
        int quantity,

        @Min(value = 0, message = "channelTick 最小为 0")
        @Max(value = 89, message = "channelTick 最大为 89")
        Integer channelTick
) {
}
