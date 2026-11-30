# blog —— 完整内容站

作者、文章、评论、标签的 jblade 内容站，重点展示 Eloquent、工厂/Seeder、
FormRequest、类组件与 API 资源。

## 运行

```bash
mvn -DskipTests install
SEED_ON_BOOT=true mvn -pl examples/blog spring-boot:run
```

打开 <http://localhost:8001>。种子会创建 3 位作者、10 篇文章、5 个标签与评论。

## 展示内容

- 七种关联中的 BelongsTo / HasMany / BelongsToMany，预加载 `withAuthor()/withTags()/withComments()`
- 作用域 `published()` / `search()`、软删除与恢复
- 工厂（状态、sequence、关系）、Seeder
- FormRequest：`unique`、`exists`、嵌套通配符、`prepareForValidation`
- 类组件 `<x-post-card :post="post" />`
- API 资源、分页（offset / cursor）、内容协商（JSON / XML / CSV）、ETag/304、CORS
- 调试工具栏
- 页面：列表、详情、发帖、评论、删除/恢复

## 路由

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/` | 已发布文章列表，支持 `?q=` |
| GET | `/posts/{slug}` | 文章详情（含已审核评论） |
| GET | `/posts/create` | 发帖表单 |
| POST | `/posts` | 创建文章 |
| POST | `/posts/{id}/comments` | 发表评论 |
| POST | `/posts/{id}/delete` | 软删除 |
| POST | `/posts/{id}/restore` | 恢复 |
| GET | `/api/posts` | 资源列表（`data` 信封） |
| GET | `/api/posts/paged` | 分页信封 |
| GET | `/api/posts/resources` | 分页 + 资源 |
| GET | `/api/posts/cursor` | 游标分页 |
| GET | `/api/posts/formats` | JSON / XML / CSV |
| GET | `/api/posts/cached` | ETag 条件请求 |

## 测试

```bash
mvn -pl examples/blog test
```

覆盖：页面 smoke、API 信封/分页/协商/ETag/CORS、工厂、表单指令、发帖、评论、
软删除/恢复、搜索、Seeder 幂等。

## 关键文件

```
app/models/{Post,Author,Comment,Tag}.java
app/http/controllers/{Post,Comment}Controller.java
app/http/requests/StorePostRequest.java
database/factories/*.java   database/seeders/BlogSeeder.java
resources/views/posts/*.jblade.html   resources/views/components/post-card.jblade.html
```
