# api —— 书签 JSON API

无模板的 headless API：Token / JWT 认证、JsonResource、分页、内容协商、
Problem JSON、OpenAPI、幂等与限流。

## 运行

```bash
mvn -DskipTests install
SEED_ON_BOOT=true mvn -pl examples/api spring-boot:run
```

端口 8010。演示用户：`demo@example.com` / `password123`。

## 换令牌

```bash
# Token
TOKEN=$(curl -s -X POST http://localhost:8010/api/auth/token \
  -H 'Content-Type: application/json' \
  -d '{"email":"demo@example.com","password":"password123"}' | jq -r .token)

curl -s http://localhost:8010/api/bookmarks -H "Authorization: Bearer $TOKEN"

# JWT
JWT=$(curl -s -X POST http://localhost:8010/api/auth/jwt \
  -H 'Content-Type: application/json' \
  -d '{"email":"demo@example.com","password":"password123"}' | jq -r .token)

curl -s http://localhost:8010/api/me/jwt -H "Authorization: Bearer $JWT"
```

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/token` | 邮箱密码换 opaque token |
| POST | `/api/auth/jwt` | 邮箱密码换 JWT |
| GET | `/api/me` | `auth:api` 当前用户 |
| GET | `/api/me/jwt` | `auth:jwt` 当前用户 |
| GET | `/api/bookmarks` | 分页列表（`data/links/meta`） |
| POST | `/api/bookmarks` | 新建（422 校验） |
| GET | `/api/bookmarks/{id}` | 单个 |
| PUT/PATCH | `/api/bookmarks/{id}` | 更新 |
| DELETE | `/api/bookmarks/{id}` | 删除（204） |
| GET | `/api/bookmarks/formats` | JSON / XML / CSV |
| POST | `/api/bookmarks/idempotent` | `Idempotency-Key` 幂等创建 |
| GET | `/api/ping` | 限流演示（2 次/分钟） |

- 404 / 500 是 RFC 7807 `application/problem+json`；422 是字段错误 JSON。
- 越权访问别人的书签返回 404，不暴露「存在但不属于你」。

## OpenAPI

```bash
jaravel openapi:generate --output=openapi.json
jaravel openapi:diff openapi.json
```

`ApiTest.openApi` 会在测试里生成并断言路径与 `@ApiDoc` 摘要。
`JsonResource.toArray` 的响应 schema 由 `jaravel-api-processor` 在编译期提取。

## 测试

```bash
mvn -pl examples/api test
```

13 条测试：两种 guard、CRUD、分页、内容协商、Problem JSON、幂等、限流、
OpenAPI、跨用户隔离与 Seeder 幂等。

## 关键文件

```
app/http/controllers/AuthController.java     token / JWT 签发
app/http/controllers/BookmarkController.java CRUD + 协商 + 幂等
app/http/resources/BookmarkResource.java
config/auth.yml   config/api.yml   config/cache.yml
database/seeders/DatabaseSeeder.java
```
