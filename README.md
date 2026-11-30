<div align="center">

# Jaravel

**Laravel 级开发体验，构建在 Spring Boot 之上。**

路由即方法引用 · 编译期类型安全 · 零运行时反射 · 虚拟线程

[![CI](https://github.com/MutouLee/Jaravel/actions/workflows/ci.yml/badge.svg)](https://github.com/MutouLee/Jaravel/actions/workflows/ci.yml)
[![docs](https://github.com/MutouLee/Jaravel/actions/workflows/docs.yml/badge.svg)](https://mutoulee.github.io/Jaravel/)
[![Maven Central](https://img.shields.io/maven-central/v/net.dobeen.jaravel/jaravel-spring-boot-starter?label=Maven%20Central)](https://central.sonatype.com/artifact/net.dobeen.jaravel/jaravel-spring-boot-starter)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-21%2B-orange.svg)](https://adoptium.net/)

[文档站](https://mutoulee.github.io/Jaravel/) ·
[快速开始](https://mutoulee.github.io/Jaravel/quickstart/) ·
[示例](#示例) ·
[English](https://mutoulee.github.io/Jaravel/en/)

</div>

---

Jaravel 不是另一个 Web 框架，也不是 Spring 的替代品，而是构建在 Spring Boot 之上的**开发体验层**：向下复用 Spring 的 IoC、AOP、事务、嵌入式容器与整个三方生态；向上提供 Laravel 风格、有唯一正确答案、编译期类型安全的 API。一个 `jaravel-spring-boot-starter` 即可接入，现有 Spring 技术栈照常使用。

- **Laravel 的心智模型** —— 路由、模型、迁移、验证、队列、事件、调度、邮件、通知、广播，命名与用法直接对应。
- **Spring 的底座** —— 复用 IoC、AOP、事务、嵌入式容器、Actuator 与整个三方生态；任何 Spring 库都能照常使用。
- **Java 的类型安全** —— 路由是方法引用，模型列是编译期字段；注解处理器生成元模型与索引，零运行时反射，IDE 可跳转、可重构。

## 核心特性

- **路由与 HTTP** —— 方法引用路由 DSL、`resource` 资源路由、分组与中间件、统一异常处理、Problem JSON、内容协商（JSON / XML / CSV）
- **Eloquent ORM** —— Active Record、七种关联、预加载（从根上解决 N+1）、软删除、作用域、模型事件、快照脏检查
- **迁移与验证** —— Schema DSL、checksum 漂移检测、Seeder、60+ 验证规则、嵌套通配符、FormRequest
- **jblade 模板** —— Blade 语法、类组件、布局 / 区块、构建期预编译为 class，错误定位到 `.jblade.html` 行号
- **认证与权限** —— Session / Token / JWT guard、Gate / Policy、邮箱验证、密码重置、RBAC、TOTP 二步验证
- **队列与调度** —— database / redis / rabbitmq / sqs 驱动、链式与批量任务、失败任务面板、多实例调度去重
- **广播 / 邮件 / 通知 / 存储** —— `ShouldBroadcast`、频道鉴权、Pusher 协议子集、Mailable 组件、多渠道通知、上传安全
- **缓存与会话** —— 7 个缓存驱动、标签失效、原子锁、限流器；4 个会话驱动、Flash、CSRF
- **API 工具链** —— JsonResource、分页、`openapi:generate` / `openapi:diff`、`@ApiDoc` 与响应 schema 的注解处理器
- **开发体验** —— 45 条 Artisan 风格命令、`jaravel new`、`install:auth`、`tinker`、热重载、调试工具栏
- **测试** —— FeatureTest 三层基类、HTTP / 数据库断言、并行测试、Playwright 浏览器测试、Testcontainers
- **性能** —— 路由前缀索引、jblade 构建期预编译、`jaravel-cli` native（启动中位约 86 ms）

## 快速开始

### 新项目：一条命令

```bash
jaravel new myapp
cd myapp
mvn spring-boot:run
```

打开 <http://localhost:8000>。`--preset=api` 生成纯 JSON 项目，`--preset=minimal` 生成最小骨架。

CLI 的安装方式（Linux x86_64 native / jar + 依赖）见[安装文档](https://mutoulee.github.io/Jaravel/installation/)。

### 已有 Maven 项目：引入 starter

```xml
<properties>
  <jaravel.version>1.0.0</jaravel.version>
</properties>

<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>net.dobeen.jaravel</groupId>
      <artifactId>jaravel-bom</artifactId>
      <version>${jaravel.version}</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <dependency>
    <groupId>net.dobeen.jaravel</groupId>
    <artifactId>jaravel-spring-boot-starter</artifactId>
  </dependency>
</dependencies>
```

> 如果同时使用 Spring Boot BOM，把 `jaravel-bom` 放在它**之前** import —— 它带同一 patch 线的安全覆盖。

### 30 分钟快速开始

从空目录到页面、JSON 接口与完整认证流程：

**[文档站 · 快速开始 →](https://mutoulee.github.io/Jaravel/quickstart/)**

## 代码预览

```java
// routes/WebRoutes.java —— 方法引用，改方法名会编译失败
public class WebRoutes implements RouteDefinition {
    @Override public void define(Router r) {
        r.get("/posts/{id}", PostController::show).name("posts.show");
        r.resource("/posts", PostController.class).except("destroy");
    }
}
```

```java
// app/models/Post.java —— 标量列是 public 字段，关联用类级注解
@Model(table = "posts")
@SoftDeletes
@BelongsTo(name = "author", target = User.class)
@HasMany(name = "comments", target = Comment.class)
public class Post extends PostBase {
    @Id public Long id;
    public String title;
    public String body;

    @Scope public static Query<Post> published(Query<Post> q) {
        return q.whereNotNull(Post_.publishedAt);
    }
}
```

```java
var posts = Post.query()
        .published()
        .with(Post_.author, Post_.comments)      // 预加载，从根上解决 N+1
        .orderByDesc(Post_.createdAt)
        .paginate(15);

Post p = Post.findOrFail(1L);
p.title = "新标题";
p.save();                                        // 与快照比对，只 UPDATE 变化的列
```

```html
{{-- resources/views/posts/index.jblade.html --}}
@params(Paginator<Post> posts)
@extends('layouts.app')

@section('content')
  @forelse (posts as post)
    <x-post-card :post="post" />
  @empty
    <p>@lang('posts.empty')</p>
  @endforelse
  {{ posts.links() }}
@endsection
```

完整 API 参考见[文档站 · API 参考](https://mutoulee.github.io/Jaravel/api-reference/)。

## 文档

| 入口 | 内容 |
|---|---|
| [文档站](https://mutoulee.github.io/Jaravel/) | 安装、指南、迁移与 API 参考（中 / [EN](https://mutoulee.github.io/Jaravel/en/)） |
| [快速开始（30 分钟）](https://mutoulee.github.io/Jaravel/quickstart/) | 从空目录到页面、接口与认证 |
| [从 Laravel 迁移](https://mutoulee.github.io/Jaravel/migrate-from-laravel/) | 概念对照与写法映射 |
| [从 Spring Boot 迁移](https://mutoulee.github.io/Jaravel/migrate-from-spring-boot/) | 渐进接入与共存方式 |
| [API 参考](https://mutoulee.github.io/Jaravel/api-reference/) | 公开类型与模块索引 |

## 示例

先在仓库根目录执行 `mvn -DskipTests install`，然后任选一个：

| 示例 | 故事 | 端口 | 启动 |
|---|---|---|---|
| [`starter`](examples/starter) | 10 分钟上手：路由、jblade、CRUD、校验 | 8000 | `SEED_ON_BOOT=true mvn -pl examples/starter spring-boot:run` |
| [`blog`](examples/blog) | 完整内容站：Eloquent、组件、工厂、API 资源 | 8001 | `SEED_ON_BOOT=true mvn -pl examples/blog spring-boot:run` |
| [`auth`](examples/auth) | 账户与安全：认证、2FA、RBAC、Policy | 8002 | `SEED_ON_BOOT=true mvn -pl examples/auth spring-boot:run` |
| [`async`](examples/async) | 异步与实时：队列、调度、邮件、通知、广播 | 8003 | `SEED_ON_BOOT=true QUEUE_WORKER_ENABLED=true mvn -pl examples/async spring-boot:run` |
| [`api`](examples/api) | 书签 JSON API：Token/JWT、OpenAPI、幂等、限流 | 8010 | `SEED_ON_BOOT=true mvn -pl examples/api spring-boot:run` |
| [`saas`](examples/saas) | 共享库多租户 issue tracker | 8020 | `SEED_ON_BOOT=true mvn -pl examples/saas spring-boot:run` |

每个示例目录都有独立 README；完整矩阵见 [`examples/README.md`](examples/README.md) 与
[文档站示例页](https://mutoulee.github.io/Jaravel/examples/)。默认零外部服务。

## 环境要求

| 项 | 要求 |
|---|---|
| JDK | **21+**（Temurin / GraalVM 21） |
| 构建工具 | Maven **3.9+**（Gradle 支持计划在 v1.1） |
| 开发数据库 | SQLite（默认，零配置） |
| 生产数据库 | PostgreSQL / MySQL |
| 运行时底座 | Spring Boot 3.5.x（可替换 adapter，非硬绑定） |
| 许可证 | Apache-2.0 |

## 模块结构

<details>
<summary><strong>45 个 reactor 模块：37 个框架模块 + BOM / 覆盖率 + 6 个示例</strong></summary>

| 分组 | 模块 |
|---|---|
| 基础 | `jaravel-support`、`jaravel-core` |
| HTTP / 视图 | `jaravel-http`、`jaravel-routing`、`jaravel-view` |
| 数据 | `jaravel-database`、`jaravel-eloquent`、`jaravel-eloquent-processor`、`jaravel-migration`、`jaravel-validation` |
| 安全 / 会话 | `jaravel-auth`、`jaravel-permissions`、`jaravel-session`、`jaravel-cache` |
| 异步 | `jaravel-queue`、`jaravel-dashboard`、`jaravel-events`、`jaravel-events-processor`、`jaravel-scheduler`、`jaravel-broadcasting` |
| 配套 | `jaravel-mail`、`jaravel-notifications`、`jaravel-storage`、`jaravel-api`、`jaravel-api-processor`、`jaravel-http-client` |
| 工具链 | `jaravel-console`、`jaravel-cli`、`jaravel-maven-plugin`、`jaravel-devtools`、`jaravel-testing` |
| Spring 集成 | `jaravel-spring-boot-starter`、`jaravel-security-bridge`、`jaravel-archunit-rules` |
| 集成测试 | `jaravel-auth-tests`、`jaravel-eloquent-tests`、`jaravel-events-tests` |
| BOM / 覆盖率 | `jaravel-bom`、`jaravel-coverage` |
| 示例 | `examples/{starter,blog,auth,async,api,saas}` |

`docs-site/` 是面向使用者的文档站，`benchmark/` 是 JMH、JPA 对照与端到端吞吐基准。

</details>

## 构建与测试

```bash
# 全量构建 + 默认测试套件
mvn install

# 依赖收敛与安全基线
mvn -Psecurity -DskipTests validate

# 文档站
cd docs-site && pip install -r requirements.txt && mkdocs build --strict
```

当前 `main` 分支：**3062 个测试，0 失败 / 12 skipped**（默认套件，不依赖任何外部服务）。Redis / RabbitMQ / SQS / DynamoDB 的驱动契约测试由 CI 的 `brokers` 作业在真实容器上单独执行。

从源码构建 CLI：

```bash
mvn -DskipTests install
mvn -pl jaravel-cli -am package
# Linux x86_64 native：jaravel-cli/target/jaravel
# 其它平台：jaravel-cli/target/jaravel-cli-1.0.0.jar + 运行时依赖
```

## 项目状态

- **1.0.0** 已发布到 Maven Central（2026-11-27），`v1.0.0` tag 已推送；GitHub Release 的 native CLI 资产收尾中。
- 默认套件 **3062 个测试全绿**；37 个框架模块、6 个示例全部在 reactor 中构建。
- 安全响应：[SECURITY.md](SECURITY.md)。
- 当前边界：仅支持 Java 21+；Gradle 支持计划在 v1.1；Web 应用 GraalVM native 不在范围（ADR-019）；Kafka 不作为队列驱动（事件流语义需独立设计）。

## 贡献

欢迎 issue 与 PR。

1. 先开 issue 描述问题或方案，避免重复劳动；
2. `mvn install` 确保全量测试通过；
3. 行为变更请同步更新 `docs-site/` 中的使用文档；
4. 提交信息沿用现有风格（`feat:` / `fix:` / `docs:` / `test:` / `chore:`）。

## 许可证

[Apache-2.0](LICENSE)
