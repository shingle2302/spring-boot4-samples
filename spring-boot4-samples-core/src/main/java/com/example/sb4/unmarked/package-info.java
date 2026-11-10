/**
 * 新特性⑭:{@code @NullUnmarked} —— JSpecify 体系里与 {@code @NullMarked} 配套的
 * "局部解除空安全标记"注解(Framework 7 全面拥抱 JSpecify 的另一半)。
 *
 * <p>典型场景:对接尚未做空安全标注的旧代码/第三方 API。本包整体标注
 * {@code @NullUnmarked} 后,里面所有类型默认回退到"未检查"状态:
 * <ul>
 *   <li>字段/参数/返回值可以自然返回 {@code null},不需要再标 {@code @Nullable}</li>
 *   <li>编译器对包内代码不再做空值流动检查(null 检查既不强制、也不告警)</li>
 *   <li>与 {@code @NullMarked} 包对照见 {@code com.example.sb4.nullsafety}</li>
 * </ul>
 *
 * <p>同一个应用里可以"默认全区 @NullMarked,个别旧代码包 @NullUnmarked"地渐进迁移。
 *
 * <p>注:package-info.java 的语法特殊 —— package 声明在 import 之前,
 * 与普通类文件的"import 在前"相反。
 */
@NullUnmarked
package com.example.sb4.unmarked;

import org.jspecify.annotations.NullUnmarked;
