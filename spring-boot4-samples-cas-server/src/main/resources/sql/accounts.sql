-- CAS JDBC 认证源种子脚本(H2):
-- 由 jdbc 连接串的 INIT=RUNSCRIPT 在库首次创建时执行,下发幂等语句保证重复执行安全。
-- 密码列为"裸 BCrypt 哈希"(不带 {bcrypt} 等前缀),与 application.properties 的
-- cas.authn.jdbc.query[0].password-encoder.type=BCRYPT 配套;
-- 演示账号 casdemo / employee 的密码均为 Sb4Demo!2028(与我仓演示密语一致)。
-- 三种登录标识:账号(username)/邮箱(email)/手机号(phone),SQL 用 ? IN (...) 一次绑定匹配。

CREATE TABLE IF NOT EXISTS demo_accounts (
    username    VARCHAR(64) PRIMARY KEY,
    password    VARCHAR(100) NOT NULL,
    display_name VARCHAR(128),
    email       VARCHAR(128),
    phone       VARCHAR(20),
    disabled    BOOLEAN DEFAULT FALSE,
    expired     BOOLEAN DEFAULT FALSE
);

MERGE INTO demo_accounts (username, password, display_name, email, phone, disabled, expired) KEY(username) VALUES
  ('casdemo', '$2a$10$acOuAmBCXrcaCrFQaBY2LOdNEtvkABSMeYk3IB9Tq7b4d9MaxhakS', '样例用户 CAS Demo', 'casdemo@example.local', '13800138000', FALSE, FALSE);

MERGE INTO demo_accounts (username, password, display_name, email, phone, disabled, expired) KEY(username) VALUES
  ('employee', '$2a$10$acOuAmBCXrcaCrFQaBY2LOdNEtvkABSMeYk3IB9Tq7b4d9MaxhakS', '样例员工 Employee', 'employee@example.local', '13900139000', FALSE, FALSE);
