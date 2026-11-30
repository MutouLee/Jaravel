# Jaravel 示例

六个独立示例，覆盖从 10 分钟上手到多租户 SaaS 的完整场景。它们都在 Maven reactor 中构建，
默认使用 SQLite / database 队列 / log 邮件 —— **不需要 Docker、Redis、broker 或 npm**。

先在仓库根目录构建框架：

```bash
mvn -DskipTests install
```

然后任选一个：

| 示例 | 故事 | 端口 | 启动 |
|---|---|---|---|
| [starter](starter) | 10 分钟上手：路由、jblade、CRUD、校验 | 8000 | `SEED_ON_BOOT=true mvn -pl examples/starter spring-boot:run` |
| [blog](blog) | 完整内容站：Eloquent、组件、工厂、API 资源 | 8001 | `SEED_ON_BOOT=true mvn -pl examples/blog spring-boot:run` |
| [auth](auth) | 账户与安全：认证、2FA、RBAC、Policy | 8002 | `SEED_ON_BOOT=true mvn -pl examples/auth spring-boot:run` |
| [async](async) | 异步与实时：队列、调度、邮件、通知、广播 | 8003 | `SEED_ON_BOOT=true QUEUE_WORKER_ENABLED=true mvn -pl examples/async spring-boot:run` |
| [api](api) | 书签 JSON API：Token/JWT、OpenAPI、幂等、限流 | 8010 | `SEED_ON_BOOT=true mvn -pl examples/api spring-boot:run` |
| [saas](saas) | 共享库多租户 issue tracker | 8020 | `SEED_ON_BOOT=true mvn -pl examples/saas spring-boot:run` |

## 演示数据

| 示例 | 演示账号 / 租户 |
|---|---|
| starter | 3 条待办 |
| blog | 3 位作者、10 篇文章、标签与评论 |
| auth | `admin@example.com` / `member@example.com`，密码 `password123`（admin 有 `admin` 角色） |
| async | 2 个客户、3 张发票 |
| api | `demo@example.com` / `password123` |
| saas | `alpha` / `beta` 两个租户，各 2 个项目、4 条 issue |

## 测试

```bash
mvn -pl examples/starter test
mvn -pl examples/blog test
mvn -pl examples/auth test
mvn -pl examples/async test
mvn -pl examples/api test
mvn -pl examples/saas test
```

默认测试不依赖外部服务。可选开关：

```bash
# 浏览器测试（starter）
mvn -pl examples/starter -am test -Djaravel.browser.enabled=true

# 真实数据库（starter 的 MySQL / PostgreSQL）
mvn test -Djaravel.testcontainers=true
```

## 功能矩阵

| 能力 | starter | blog | auth | async | api | saas |
|---|---|---|---|---|---|---|
| 路由 / 中间件 / jblade | ★ | ★ | | | | |
| Eloquent 关联 / 预加载 / 软删除 | | ★ | | | | ★ |
| 迁移 / Seeder / 工厂 | ★ | ★ | ★ | ★ | ★ | ★ |
| 验证 / FormRequest | ★ | ★ | ★ | ★ | ★ | ★ |
| 会话认证 / 2FA / RBAC | | | ★ | | | |
| 队列 / 调度 / 邮件 / 通知 / 广播 | | | | ★ | | |
| 缓存 / 会话 / 限流 | | | ★ | ★ | ★ | |
| API 资源 / 分页 / 内容协商 | | ★ | | | ★ | ★ |
| OpenAPI / JWT | | | | | ★ | |
| 存储 / 上传 | | | ★ | ★ | | |
| 多租户 | | | | | | ★ |
| 浏览器 / Testcontainers / 并行测试 | ★ | | | | | |

★ = 该示例的主动展示；空白表示不在该示例范围内。

## 说明

- 所有端口都可以用 `SERVER_PORT` 覆盖。
- 示例都是独立 Maven 工程，不继承 `jaravel-parent`，但会先 import `jaravel-bom`。
- `SEED_ON_BOOT` 默认关闭；上面的启动命令显式打开。Seeder 都是幂等的。
- 需要生产驱动（Redis / RabbitMQ / SQS）时看 [async](async) 的 `docker-compose.yml` 与 README。
