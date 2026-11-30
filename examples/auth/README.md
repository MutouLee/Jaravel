# auth —— 账户与安全

注册、登录、记住我、密码重置、邮箱验证、TOTP 二步验证、RBAC 与 Policy。
认证接口是 **JSON-first**：示例聚焦后端流程，只有 2FA 与 notes 页使用 jblade。

## 运行

```bash
mvn -DskipTests install
SEED_ON_BOOT=true mvn -pl examples/auth spring-boot:run
```

端口 8002。演示账号：

| 账号 | 密码 | 角色 |
|---|---|---|
| `admin@example.com` | `password123` | `admin`（含 `publish-posts` 权限） |
| `member@example.com` | `password123` | 无 |

## 认证流程

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/register` | 注册并登录（JSON / 表单） |
| POST | `/login` | 登录，失败按账号 + IP 节流 |
| POST | `/logout` | 登出并轮换 CSRF |
| POST | `/forgot-password` | 发送重置链接（默认写日志） |
| POST | `/reset-password` | 重置密码 |
| GET | `/email/verify/{id}/{hash}` | 签名验证链接 |
| POST | `/email/verification-notification` | 重发验证 |
| POST | `/api-token` | 用会话换 Bearer token |
| GET/POST | `/settings/two-factor` | TOTP 设置与确认 |
| GET/POST | `/two-factor` | 二步验证挑战 |
| GET | `/notes/page` | Policy + @can 演示页 |
| GET | `/permission-demo/role` | `role:admin` 中间件演示 |
| GET | `/permission-demo/publish` | `permission:publish-posts` 演示 |

API 侧还有 `auth:api` 保护的 `/api/me`、`/api/notes` CRUD（Policy 按对象判权），
以及 `POST /api/avatar` 等上传接口。

## 测试

```bash
mvn -pl examples/auth test
```

133 条测试覆盖：注册/登录/登出/remember、密码重置、邮箱验证、2FA、
RBAC/Policy、登录节流、上传安全、会话/CSRF、Seeder 幂等。

## 关键文件

```
app/http/controllers/AuthController.java     注册/登录/重置/验证
app/http/controllers/TwoFactorController.java  TOTP
app/http/controllers/NoteController.java      Policy 示例
app/policies/NotePolicy.java
config/auth.yml   config/hashing.yml   config/session.yml   config/uploads.yml
database/seeders/DatabaseSeeder.java          演示账号 + admin 角色
```

> 需要 `install:auth` 生成的完整页面时，在任意新项目里运行 `jaravel install:auth`；
> 本示例保留 JSON-first，是为了让认证流程的断言不被模板解析干扰。
