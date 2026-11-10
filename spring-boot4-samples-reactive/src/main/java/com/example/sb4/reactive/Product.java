package com.example.sb4.reactive;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 生产实践:R2DBC 实体(record 不可变形态)。
 *
 * <p>启动 schema.sql 先建表;id 由 H2 自增列生成。
 */
@Table("products")
public record Product(
        @Id Long id,
        String name) {

    public Product(String name) {
        this(null, name);
    }
}
