package com.example.sb4.nullsafety;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * 因为 package-info 里已 @NullMarked,这里的 {@code nickname} 必须
 * 用 {@code @Nullable} 显式声明"可空",否则编译器/IDE 会告警。
 */
@Service
public class GreetingService {

    public String greet(String name, @Nullable String nickname) {
        if (nickname == null) {
            return "Hello, " + name + "!";
        }
        // 进入此处后 nickname 已经过空检查,静态分析不再告警
        return "Hi, " + name + " (a.k.a. " + nickname.trim() + ")";
    }
}
