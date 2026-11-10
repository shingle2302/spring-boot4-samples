-- 标识符加双引号:让 H2 以精确小写存储,Spring Data R2DBC 生成的 SQL 也是带引号小写
CREATE TABLE IF NOT EXISTS "products" (
    "id"   BIGINT AUTO_INCREMENT PRIMARY KEY,
    "name" VARCHAR(255) NOT NULL
);

INSERT INTO "products" ("name") VALUES ('键盘');
INSERT INTO "products" ("name") VALUES ('显示器');
