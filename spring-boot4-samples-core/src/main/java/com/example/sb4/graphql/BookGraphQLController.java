package com.example.sb4.graphql;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * GraphQL 查询控制器。schema 见 resources/graphql/schema.graphqls(默认扫描位置)。
 *
 * <p>验证:
 * <pre>
 * curl -s http://localhost:8080/graphql -H 'Content-Type: application/json' -d '{
 *   "query":"{ books(first: 2) { id name author { name } } }"
 * }'
 * # 或直接打开 GraphiQL 页面:http://localhost:8080/graphiql
 * </pre>
 */
@Controller
public class BookGraphQLController {

    private static final List<Book> BOOKS = List.of(
            new Book("book-1", "Spring Boot 4 升级指南", 480),
            new Book("book-2", "Spring GraphQL in Action", 360),
            new Book("book-3", "Modern Java 21+", 560));

    private static final Map<String, Author> AUTHORS = Map.of(
            "book-1", new Author("a-1", "Spring 团队"),
            "book-2", new Author("a-2", "Spring GraphQL 社区"),
            "book-3", new Author("a-3", "OpenJDK 社区"));

    @QueryMapping
    public Optional<Book> bookById(@Argument String id) {
        return BOOKS.stream().filter(b -> b.id().equals(id)).findFirst();
    }

    @QueryMapping
    public List<Book> books(@Argument Integer first) {
        return BOOKS.subList(0, first == null || first > BOOKS.size() ? BOOKS.size() : first);
    }

    /**
     * Book.author 字段的解析器(N+1 场景可交给 BatchLoader/@BatchMapping)。
     */
    @SchemaMapping(typeName = "Book", field = "author")
    public Author author(Book book) {
        return AUTHORS.getOrDefault(book.id(), new Author("unknown", "佚名"));
    }
}
