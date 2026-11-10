package com.example.sb4.unmarked;

/**
 * 模拟一段"旧时代"的工具代码:没有空安全意识,可能返回 null。
 *
 * <p>在 {@code @NullMarked} 包里这种写法编译不过/必须逐个补 {@code @Nullable};
 * 本包是 {@code @NullUnmarked},所以像 {@link #tidy} 返回 null 无需任何注解,
 * 编译器也不会再 complains。这类类就是 @NullUnmarked 的典型适用对象
 * (旧代码/未迁移的第三方库)。
 */
public class LegacyTextFormatter {

    /**
     * 去掉首尾空白;输入为空白时返回 null ——不标注、不检查,纯粹"旧风格"。
     */
    public String tidy(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.strip();
    }
}
