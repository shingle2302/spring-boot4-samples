/**
 * 新特性⑥:Spring Framework 7 + Spring Boot 4 的空安全体系统一为 JSpecify。
 *
 * <p>本包整体 {@code @NullMarked}:除非显式标注 {@code @Nullable},
 * 包内所有参数、返回值、字段默认不可空。
 * Boot 3 时代 Spring 生态用自维护的 {@code org.springframework.lang} 系列,
 * 与 IDE/第三方注解互不一致;升级到 Boot 4 后生态注解统一为 JSpecify 标准。
 *
 * <p>注意:package-info.java 的语法特殊 —— package 声明在 import 之前,
 * 且 {@code @NullMarked} 必须真实标注在 package 上(只 import 不标注不生效!)。
 */
@NullMarked
package com.example.sb4.nullsafety;

import org.jspecify.annotations.NullMarked;
