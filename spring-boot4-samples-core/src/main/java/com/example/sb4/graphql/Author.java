package com.example.sb4.graphql;

/**
 * Book 关联的作者,用于演示 GraphQL 的 @SchemaMapping(字段解析)。
 */
public record Author(String id, String name) {
}
