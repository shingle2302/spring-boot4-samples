package com.example.sb4.unmarked;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 新特性⑭:{@code @NullUnmarked} 演示端点(Framework 7 / JSpecify)。
 *
 * <p>{@link LegacyTextFormatter} 在本包({@code @NullUnmarked})里声明了"可能返回 null"
 * 而无需 {@code @Nullable};调用方(URL 侧的用户)要自己做防空。这正是
 * "旧代码局部解除标记"的工作方式 —— 与 `nullsafety` 包里的 {@code @NullMarked} 互补。
 *
 * <p>验证:
 * <pre>
 * curl 'http://localhost:8080/unmarked/tidy?text=hello'
 * curl 'http://localhost:8080/unmarked/tidy?text=%20'   # 空白 → tidyOutside:null
 * </pre>
 */
@RestController
public class UnmarkedDemoController {

    private final LegacyTextFormatter legacyFormatter = new LegacyTextFormatter();

    @GetMapping("/unmarked/tidy")
    public Map<String, Object> tidy(@RequestParam(required = false) String text) {
        // tidy() 在 @NullUnmarked 包内声明,签名上没有 @Nullable;
        // 调用方框架无法推断,只能自行防御(这里手动判空)
        String tidy = legacyFormatter.tidy(text);

        return Map.of(
                "feature", "JSpecify @NullUnmarked:局部解除空安全标记的旧代码区域",
                "input", text == null ? "(未传参)" : text,
                "tidyOutside", String.valueOf(tidy),
                "isEmpty", (tidy == null));
    }
}
