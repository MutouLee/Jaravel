# starter —— 10 分钟上手

一个完整的小型 Todo 应用：页面路由、会话 + CSRF、jblade 模板、Eloquent CRUD、
FormRequest 校验、编辑与筛选，以及一整套测试示例。

## 运行

```bash
# 在仓库根目录
mvn -DskipTests install

SEED_ON_BOOT=true mvn -pl examples/starter spring-boot:run
```

打开 <http://localhost:8000>。默认数据库是 `storage/starter.db`，种子会插入 3 条待办。

## 这个示例展示什么

- `web` 中间件组：StartSession + VerifyCsrfToken；表单用 `@csrf`
- 方法引用路由、`whereNumber`、`r.view(...)`
- jblade 布局、`@extends/@section/@forelse/@error/@old/@method`
- Eloquent 基本 CRUD、`@Fillable`、源生查询构造器
- FormRequest：创建/更新共用一套规则
- flash 消息：控制器 `Redirect.with(...)`，模板读取
- 筛选：`/?filter=active|done`
- 测试：FeatureTest、CSRF 419、校验回跳、浏览器、Testcontainers、并行测试

## 测试

```bash
mvn -pl examples/starter test

# 可选：真实浏览器 / 真实数据库
mvn -pl examples/starter -am test -Djaravel.browser.enabled=true
mvn test -Djaravel.testcontainers=true
```

## 关键文件

```
routes/WebRoutes.java                    页面的 web 组 + JSON 接口
app/http/controllers/TodoController.java CRUD / 编辑 / 筛选
app/http/requests/TodoRequest.java       校验规则
resources/views/todos/*.jblade.html      列表、编辑、关于页
database/seeders/DatabaseSeeder.java     幂等种子
```

想看更完整的 Eloquent，继续看 [blog](../blog)；想看认证，看 [auth](../auth)。
