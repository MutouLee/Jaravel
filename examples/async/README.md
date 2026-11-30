# async —— 异步与实时

发票处理流水线：队列投递、重试、失败归档、唯一性、链、批、调度、邮件、
站内通知、广播/WebSocket、队列面板与幂等。

## 运行

默认使用 **database 队列 + log 邮件 + log 广播**，不需要任何外部服务。

```bash
mvn -DskipTests install

# 一个进程同时跑 web 与 worker（演示用）
SEED_ON_BOOT=true QUEUE_WORKER_ENABLED=true \
  mvn -pl examples/async spring-boot:run
```

打开 <http://localhost:8003>，队列面板在 `/_jaravel/dashboard`。

生产部署把 worker 拆出去：

```bash
# 终端 1：web（worker 保持默认 false）
SEED_ON_BOOT=true mvn -pl examples/async spring-boot:run

# 终端 2：独立 worker
jaravel queue:work --queue=mail,reports,default
```

演示数据：2 个客户、3 张未发送发票（`SEED_ON_BOOT=true`）。

## 接口

| 方法 | 路径 | 演示的投递形式 |
|---|---|---|
| POST | `/api/invoices` | 普通入队（唯一任务） |
| POST | `/api/invoices/{invoice}/remind` | 延迟投递 |
| POST | `/api/invoices/{invoice}/send-now` | 同步执行（调试用） |
| POST | `/api/invoices/{invoice}/pipeline` | 链 + catch |
| POST | `/api/statements` | 批量任务 |
| GET | `/api/batches/{batch}` | 批次进度 |
| DELETE | `/api/batches/{batch}` | 取消批次 |
| GET | `/_jaravel/dashboard` | 队列面板 |

创建发票支持 `amount`、`order_no`、`customer_email`、`customer_name`；
非法金额在入口返回 422。

## 可选生产驱动

仓库自带 `docker-compose.yml`：

```bash
docker compose up -d

# Redis
QUEUE_CONNECTION=redis QUEUE_WORKER_ENABLED=true \
  mvn -pl examples/async spring-boot:run

# RabbitMQ
QUEUE_CONNECTION=rabbitmq QUEUE_WORKER_ENABLED=true \
  mvn -pl examples/async spring-boot:run
```

SQS 的配置在 `config/queue.yml` 的 `sqs` 连接里，用 `QUEUE_CONNECTION=sqs`
与 AWS 环境变量切换。

## 测试

```bash
mvn -pl examples/async test
```

79 条测试覆盖：投递/延迟/同步、重试与失败补偿、唯一性、链、批、调度、
邮件、通知、广播 e2e、面板、幂等、自定义命令、Seeder。

## 关键文件

```
app/jobs/*.java                队列任务（链/批/失败回调）
app/mail/InvoiceSent.java      入队邮件
app/notifications/InvoiceReady.java
config/queue.yml               database / redis / rabbitmq / sqs
config/schedule.yml            进程内调度
routes/*.java                  发票与幂等接口
```
