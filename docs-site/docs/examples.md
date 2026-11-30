# 示例

六个独立示例，覆盖从 10 分钟上手到多租户 SaaS。全部在 Maven reactor 中构建，
默认使用 SQLite / database 队列 / log 邮件，**不需要 Docker、Redis、broker 或 npm**。

先在仓库根目录构建框架：

```bash
mvn -DskipTests install
```

## 运行

| 示例 | 故事 | 端口 | 启动 |
|---|---|---|---|
| [starter](https://github.com/MutouLee/Jaravel/tree/main/examples/starter) | 10 分钟上手：路由、jblade、CRUD、校验 | 8000 | `SEED_ON_BOOT=true mvn -pl examples/starter spring-boot:run` |
| [blog](https://github.com/MutouLee/Jaravel/tree/main/examples/blog) | 完整内容站：Eloquent、组件、工厂、API 资源 | 8001 | `SEED_ON_BOOT=true mvn -pl examples/blog spring-boot:run` |
| [auth](https://github.com/MutouLee/Jaravel/tree/main/examples/auth) | 账户与安全：认证、2FA、RBAC、Policy | 8002 | `SEED_ON_BOOT=true mvn -pl examples/auth spring-boot:run` |
| [async](https://github.com/MutouLee/Jaravel/tree/main/examples/async) | 异步与实时：队列、调度、邮件、通知、广播 | 8003 | `SEED_ON_BOOT=true QUEUE_WORKER_ENABLED=true mvn -pl examples/async spring-boot:run` |
| [api](https://github.com/MutouLee/Jaravel/tree/main/examples/api) | 书签 JSON API：Token/JWT、OpenAPI、幂等、限流 | 8010 | `SEED_ON_BOOT=true mvn -pl examples/api spring-boot:run` |
| [saas](https://github.com/MutouLee/Jaravel/tree/main/examples/saas) | 共享库多租户 issue tracker | 8020 | `SEED_ON_BOOT=true mvn -pl examples/saas spring-boot:run` |

端口都可以用 `SERVER_PORT` 覆盖。每个示例目录下有独立 README，写明了演示数据、
路由和测试命令。

## 演示数据

| 示例 | 演示账号 / 租户 |
|---|---|
| starter | 3 条待办 |
| blog | 3 位作者、10 篇文章、标签与评论 |
| auth | `admin@example.com` / `member@example.com`，密码 `password123` |
| async | 2 个客户、3 张发票 |
| api | `demo@example.com` / `password123` |
| saas | `alpha` / `beta` 两个租户 |

## 测试

```bash
mvn -pl examples/starter test
mvn -pl examples/blog test
mvn -pl examples/auth test
mvn -pl examples/async test
mvn -pl examples/api test
mvn -pl examples/saas test
```

默认测试不依赖外部服务。浏览器测试与真实数据库容器默认关闭：

```bash
mvn -pl examples/starter -am test -Djaravel.browser.enabled=true
mvn test -Djaravel.testcontainers=true
```

## 功能分布

| 能力 | 示例 |
|---|---|
| jblade / 会话 / CSRF / 表单校验 | starter |
| Eloquent 关联 / 预加载 / 软删除 / 工厂 | blog |
| 认证 / 2FA / RBAC / Policy / 上传 | auth |
| 队列 / 调度 / 邮件 / 通知 / 广播 / 面板 | async |
| Token / JWT / OpenAPI / 幂等 / 限流 | api |
| 多租户 / `@GlobalScope` / 隔离测试 | saas |

完整矩阵与说明见仓库里的
[`examples/README.md`](https://github.com/MutouLee/Jaravel/blob/main/examples/README.md)。
