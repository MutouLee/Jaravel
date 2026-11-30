# saas —— 多租户 issue tracker

共享库 + `tenant_id` 的多租户示例：租户解析、租户上下文、`@GlobalScope`、
租户隔离测试。它不是核心模块，而是 ADR-016 的 opt-in 接线方式。

## 运行

```bash
mvn -DskipTests install
SEED_ON_BOOT=true mvn -pl examples/saas spring-boot:run
```

端口 8020。所有业务接口都要带 `X-Tenant` 头：

```bash
curl http://localhost:8020/api/tenants
curl http://localhost:8020/api/projects -H 'X-Tenant: alpha'
```

演示租户：`alpha` / `beta`，各 2 个项目、每项目 2 条 issue。

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tenants` | 公开；试用时找租户 |
| GET/POST | `/api/projects` | 当前租户的项目 |
| GET | `/api/projects/{id}` | 跨租户 id → 404 |
| GET/POST | `/api/projects/{projectId}/issues` | 项目下的 issue |
| PATCH | `/api/issues/{id}` | 更新状态 `open|closed` |

缺 `X-Tenant` → 400；未知租户 → 404。

## 隔离设计

- `Project` / `Issue` 都有 `@GlobalScope`，按 `TenantContext` 过滤
- `TenantContext.require()` 是 **fail-closed**：没有租户上下文就抛异常，
  而不是返回全量数据（队列 / 控制台里误用会显式失败）
- 路由显式传 id 并在控制器内查询，不依赖 `SubstituteBindings` 的执行顺序
- 创建时 `tenant_id` 由服务端从上下文写入，不来自请求体

## 测试

```bash
mvn -pl examples/saas test
```

9 条测试：项目/issue 隔离、跨租户 404、缺头/未知租户、公开租户列表、
fail-closed、Seeder 幂等、租户列一致性。

## 关键文件

```
app/tenancy/TenantContext.java     请求作用域租户
app/tenancy/ResolveTenant.java     X-Tenant 中间件
app/models/{Tenant,Project,Issue}.java
database/seeders/DatabaseSeeder.java
```
