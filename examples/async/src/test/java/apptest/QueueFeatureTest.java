package apptest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;

import app.models.Invoice;
import app.models.Invoice_;
import app.support.BatchLedger;
import app.support.InvoiceGateway;
import net.dobeen.jaravel.database.Connection;
import net.dobeen.jaravel.queue.FailedJobStore;
import net.dobeen.jaravel.queue.JobInvoker;
import net.dobeen.jaravel.queue.Queue;
import net.dobeen.jaravel.queue.QueueManager;
import net.dobeen.jaravel.queue.QueueWorker;
import net.dobeen.jaravel.queue.WorkerOptions;
import net.dobeen.jaravel.testing.FeatureTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 队列切片的端到端验收。
 *
 * <h2>为什么这个测试必须存在</h2>
 * <p>v0.3 与 v0.4 一共修掉 14 个「类级单元测试全绿、真实运行时却坏掉」
 * 的缺陷,每一个都是**类与类之间的接线**:starter 没装上某个依赖、
 * 中间件没被注册、payload 没被写回、上下文没被挂上。
 *
 * <p>队列尤其容易出这类问题,因为它跨线程、跨进程、跨事务:
 * <ul>
 *   <li>投递在请求线程,执行在 worker 线程 —— 两者的数据库连接不是同一条;</li>
 *   <li>afterCommit 让投递的时机依赖事务边界;</li>
 *   <li>唯一性锁要缓存、批次要表,两者都是 starter 装的。</li>
 * </ul>
 *
 * <p>所以这里跑的是**真的 Spring 上下文 + 真的 worker + 真的 SQLite**。
 *
 * <h2>为什么不开 @Transactional 自动回滚</h2>
 * <p>{@code FeatureTest} 默认把测试体包在一个会回滚的事务里。
 * 这个测试**不能**用它:投递默认是 {@code afterCommit} 的,
 * 而那个事务永远不提交 —— 于是任务永远不入队,所有断言都会失败,
 * 且失败的样子是「队列是空的」,看起来像投递坏了。
 *
 * <p>所以整个类标了 {@link net.dobeen.jaravel.testing.WithoutRollback},清理由
 * {@link #resetState()} 手工做。这是一个真实的取舍,写在这里免得
 * 下一个人把回滚加回来 —— 加回来之后所有断言都会以「队列是空的」失败。
 */
@net.dobeen.jaravel.testing.WithoutRollback
class QueueFeatureTest extends FeatureTest {

    @Autowired Connection db;
    @Autowired QueueManager queues;
    @Autowired FailedJobStore failedJobs;
    @Autowired JobInvoker invoker;
    @Autowired InvoiceGateway gateway;
    @Autowired BatchLedger ledger;
    @Autowired net.dobeen.jaravel.scheduler.Schedule schedule;
    @Autowired net.dobeen.jaravel.scheduler.Scheduler scheduler;
    @Autowired net.dobeen.jaravel.mail.MailManager mail;
    @Autowired net.dobeen.jaravel.storage.FilesystemManager disks;
    @Autowired net.dobeen.jaravel.core.crypt.UrlSigner signer;
    @Autowired net.dobeen.jaravel.spring.JaravelStorageAutoConfiguration
            .StorageTemporaryUrlRoute temporaryUrls;

    /**
     * 「把队列跑空 / 等到回调」的耐心上限。
     *
     * <p>★ 这是一个**关于机器负载的**数字,不是一条语义断言。断言本身
     * 不放松:回调仍然要求恰好一次、队列仍然要求真的空。放宽的只是
     * 「等多久才判定它不会发生」。
     *
     * <p>原值 10 秒。本机在整个 reactor(46 个模块)一起跑时,
     * 这一组偶发超时 —— 而同样的测试单独跑、整个 examples/async 模块
     * 单独跑,各 8 次与 5 次全绿。CI 上也出现过一次。
     * 超时与否取决于当时有多少别的 JVM 在抢 CPU,
     * 而那与这些测试要验证的东西毫无关系。
     *
     * <p>失败时的现场由 {@link #queueDiagnostics} / {@link #batchDiagnostics}
     * 给出(剩余任务的 attempts 与 available_at、failed_jobs 的根因)——
     * 真的有「无限重试」或「被跳过但没删掉」时,30 秒同样会失败,
     * 而那时消息里有足够的东西定位它。
     */
    private static final Duration DRAIN_BUDGET = Duration.ofSeconds(30);

    /**
     * 测试用的收件箱 —— config/mail.yml 里注册的 array 驱动。
     *
     * <p>用 array 驱动而不是 {@code Mail.fake()}:这里要断言**渲染结果**
     * (最终的 HTML、纯文本版本、发件人),而 fake 在渲染之前就拦下了。
     * 两者的分工见 {@code ArrayTransport} 的类注释。
     */
    private net.dobeen.jaravel.mail.transport.ArrayTransport mailbox;

    @org.junit.jupiter.api.BeforeEach
    void useArrayMailer() {
        mailbox = (net.dobeen.jaravel.mail.transport.ArrayTransport) mail.mailer("array");
        mail.defaultMailer("array");
    }

    @BeforeEach
    void resetState() {
        // 顺序:先清任务,再清业务数据 —— 反过来的话期间有残留任务
        // 会去查已被删掉的发票,于是上一个测试的任务污染这一个
        // allowUnconditional:框架默认拒绝无 where 的 delete
        // (那通常是忘了加条件)。测试里清表是真的想删全表,显式表态
        db.table("jobs").allowUnconditional().delete();
        db.table("failed_jobs").allowUnconditional().delete();
        db.table("job_batches").allowUnconditional().delete();
        db.table("invoices").allowUnconditional().delete();
        db.table("notifications").allowUnconditional().delete();
        db.table("customers").allowUnconditional().delete();

        gateway.reset();
        ledger.reset();
    }

    /**
     * 起一个真 worker 把队列跑空。
     *
     * @param queueNames 消费哪些队列。**顺序是严格优先级** ——
     *                   只要前面的还有任务就不看后面的
     */
    private QueueWorker drain(String... queueNames) {
        var worker = new QueueWorker(queues, failedJobs, invoker,
                WorkerOptions.onQueues(queueNames)
                        .withConcurrency(1)
                        // 比任务执行时间长(这些任务是毫秒级),又**远小于
                        // DRAIN_BUDGET** —— 两者相等是一个真陷阱:
                        // 一条被预留住却没跑完的任务(worker 在它在飞的时候
                        // 退出了)要等保留超时才能被第二次取到,而那时
                        // drainUntil 的预算也刚好用完,于是失败消息是
                        // 「回调没触发」,看起来像批次回调坏了
                        .withRetryAfter(Duration.ofSeconds(5))
                        .withSleep(Duration.ofMillis(5))
                        .withStopWhenEmpty(true)
                        .withMaxJobs(50));
        worker.run();
        return worker;
    }

    /**
     * 跑到队列真的空为止,**等得过 backoff**。
     *
     * <p>必须有这个版本:{@code stopWhenEmpty} 的 worker 在「队列里
     * 只剩一条正在等 backoff 的任务」时看到的是空队列,于是退出。
     * 单次 drain 的结果是「重试从来没发生」,而那看起来像重试坏了。
     *
     * <p>这不是框架的问题 —— 一个真实的 worker 是长驻的,它会等到
     * 那条任务可取。{@code stopWhenEmpty} 是给测试与一次性消费用的。
     */
    private void drainIncludingRetries(String... queueNames) {
        long deadline = System.nanoTime() + DRAIN_BUDGET.toNanos();

        while (System.nanoTime() < deadline) {
            drain(queueNames);

            long pending = 0;
            for (String q : queueNames) pending += Queue.size(q);
            if (pending == 0) return;

            // 还有在等 backoff 的 —— 让它到点
            try {
                Thread.sleep(60);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        // 带上现场:只说「没跑空」查不出是谁没跑完、为什么。
        // 一条在无限重试的任务与一条被跳过但没删掉的任务,
        // 症状完全一样而原因毫不相干。
        throw new AssertionError("%s 内没能把队列跑空 —— 任务可能在无限重试。现场:%s"
                .formatted(DRAIN_BUDGET, queueDiagnostics(queueNames)));
    }

    /**
     * 队列现场 —— 只给失败消息用。
     *
     * <p>剩在队列里的每条任务:展示名、队列、尝试次数、可取时刻。
     * 「没跑空」的两种原因(无限重试 / 被跳过但没删掉)在这些列上
     * 长得完全不同:前者 attempts 在涨,后者一直是 0。
     */
    private String queueDiagnostics(String... queueNames) {
        var rows = db.table("jobs").get();
        var failed = db.table("failed_jobs").get();

        return "jobs=" + rows.stream()
                    // reserved_at 必须在这里:一条「待取」与一条「被某个
                    // worker 预留住了」的任务,在其它列上长得完全一样,
                    // 而修法毫不相干(前者是没人消费,后者是要等保留超时)
                    .map(row -> "%s@%s attempts=%s available_at=%s reserved_at=%s".formatted(
                            displayNameIn(String.valueOf(row.get("payload"))),
                            row.get("queue"), row.get("attempts"),
                            row.get("available_at"), row.get("reserved_at")))
                    .toList()
             + " · sizes=" + java.util.Arrays.stream(queueNames)
                    .map(q -> q + "=" + Queue.size(q)).toList()
             + " · failed_jobs=" + failed.stream()
                    .map(row -> row.get("display_name") + " ← " + rootCauseOf(
                            String.valueOf(row.get("exception"))))
                    .toList();
    }

    /** 从 payload JSON 里抠出 displayName,找不到就返回前 60 字 */
    private static String displayNameIn(String payload) {
        String key = "\"displayName\":\"";
        int at = payload.indexOf(key);
        if (at < 0) return payload.substring(0, Math.min(60, payload.length()));
        int from = at + key.length();
        int to = payload.indexOf('"', from);
        return to < 0 ? payload.substring(from) : payload.substring(from, to);
    }

    /**
     * 有界地重复 drain,直到 {@code done} 成立。
     *
     * <p>用于「最后一个任务会再投一个任务」的场景:链的下一环、批次回调。
     * {@code stopWhenEmpty} 的 worker 退出后,那个新任务偶尔要晚一点才
     * 可见 —— CI 上见过单次 drain 退出时回调仍在队列里,断言看到 0
     * (任务没丢,只是这一次 drain 已经退出)。这里给它一个有界的
     * 第二次机会。
     *
     * <p>断言不放松:调用方仍然断言回调**恰好一次**;10 秒还没完成时
     * 直接返回,让原始断言给出失败。
     */
    private void drainUntil(String queueName, java.util.function.BooleanSupplier done) {
        long deadline = System.nanoTime() + DRAIN_BUDGET.toNanos();

        drain(queueName);
        while (!done.getAsBoolean() && System.nanoTime() < deadline) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            drain(queueName);
        }

        // 预算用完还没成立:**把现场打出来**,但仍然让调用方的断言去失败
        // (断言不放松 —— 那条注释在上面)。不打的话 CI 上看到的只有
        // 「list 里没有 finally:…」,而「队列里还剩什么、是不是被预留住了」
        // 这两个唯一有用的信息都不在日志里
        if (!done.getAsBoolean()) {
            System.err.printf("[test] drainUntil(%s) %s 内没等到条件成立。现场:%s%n",
                    queueName, DRAIN_BUDGET, queueDiagnostics(queueName));
        }
    }

    /**
     * 只跑**一个**任务就停。
     *
     * <p>必须有这个版本:{@code drain} 的 worker 在队列空之后会
     * 「等在跑的任务结束,然后再取一次」—— 于是一个任务**新入队的**
     * 那个任务会在同一次 drain 里被跑掉。
     *
     * <p>那是正确的 worker 行为(一个长驻 worker 本就该这样),
     * 但它让「A 入队了 B」这件事在测试里看不见。
     *
     * <p>写这些测试时我连续两次按错的直觉写了断言
     * (一次在重试、一次在邮件),所以这个 helper 带着这段说明。
     */
    private void drainOne(String queue) {
        new QueueWorker(queues, failedJobs, invoker,
                WorkerOptions.onQueues(queue)
                        .withConcurrency(1)
                        .withRetryAfter(Duration.ofSeconds(30))
                        .withSleep(Duration.ofMillis(5))
                        .withStopWhenEmpty(true)
                        .withMaxJobs(1))
                .run();
    }

    private Long createInvoice(String orderNo) {
        var response = postJson("/api/invoices",
                Map.of("order_no", orderNo, "amount", 250));
        response.assertOk();
        return response.json().get("id").asLong();
    }

    /**
     * 批次相关的现场 —— 只给失败消息用。
     *
     * <p>存在的理由见 {@code callbackFiresOnceForManyJobs}:
     * 「then 没触发」的三种原因在断言失败消息里长得一样,
     * 而它们的修法完全不同。
     */
    private String batchDiagnostics(String batchId) {
        var batch = Queue.findBatch(batchId);
        var failed = db.table("failed_jobs").get();

        return "batch=%s pending=%s failed=%s succeeded=%s"
                .formatted(batchId,
                        batch.map(b -> String.valueOf(b.pendingJobs())).orElse("?"),
                        batch.map(b -> String.valueOf(b.failedJobs())).orElse("?"),
                        batch.map(b -> String.valueOf(b.succeededJobs())).orElse("?"))
             + " · queue(reports)=" + Queue.size("reports")
             + " · ledger=" + ledger.entries()
             + " · invoices=" + Invoice.query().pluck(Invoice_.id)
             + " · failed_jobs=" + failed.stream()
                    .map(row -> row.get("display_name") + " ← " + rootCauseOf(
                            String.valueOf(row.get("exception"))))
                    .toList();
    }

    /**
     * 栈里最后一个 {@code Caused by:} —— 真正的原因。
     *
     * <p>只取首行的话看到的是 worker 的包装异常
     * ({@code JobFailedException: 已尝试 1 次,达到上限 1}),
     * 而那句话对「为什么失败」一个字都没说。
     */
    private static String rootCauseOf(String stackTrace) {
        return stackTrace.lines()
                .filter(line -> line.startsWith("Caused by:"))
                .reduce((first, last) -> last)
                .orElseGet(() -> stackTrace.lines().findFirst().orElse(""));
    }

    // ================= 投递 =================

    @Nested
    @DisplayName("投递")
    class Dispatching {

        @Test
        @DisplayName("★ 接口只投递,活儿留给 worker")
        void endpointOnlyDispatches() {
            Long id = createInvoice("ORD-1");

            // 接口返回后任务**还没执行** —— 这就是队列的意义
            assertThat(Invoice.query().findOrFail(id).status)
                    .as("接口不该顺手把活儿干掉")
                    .isEqualTo("pending");
            assertThat(Queue.size("mail")).isEqualTo(1);
            assertThat(gateway.sent()).isEmpty();

            drain("mail");

            assertThat(Invoice.query().findOrFail(id).status).isEqualTo("sent");
            assertThat(gateway.sent()).containsExactly("ORD-1:250");
            assertThat(Queue.size("mail")).isZero();
        }

        @Test
        @DisplayName("★ 任务进它自己声明的队列")
        void jobGoesToItsOwnQueue() {
            createInvoice("ORD-2");

            assertThat(Queue.size("mail")).isEqualTo(1);
            assertThat(Queue.size("default"))
                    .as("SendInvoice 声明了 queue()=mail")
                    .isZero();

            // 只消费 default 的 worker 取不到它
            drain("default");
            assertThat(gateway.sent()).isEmpty();
        }

        @Test
        @DisplayName("延迟投递的任务到点之前取不出来")
        void delayedJobIsNotVisibleYet() {
            Long id = createInvoice("ORD-3");
            drain("mail");                  // 把第一个任务跑掉

            postJson("/api/invoices/" + id + "/remind", Map.of("after", 300))
                    .assertOk();

            drain("mail");
            assertThat(gateway.sent())
                    .as("延迟 300 秒的任务现在不该执行")
                    .containsExactly("ORD-3:250");
        }

        @Test
        @DisplayName("★ dispatchSync 当场执行,失败时接口就看得到")
        void syncDispatchSurfacesFailures() {
            Long id = createInvoice("ORD-4");
            db.table("jobs").allowUnconditional().delete();   // 丢掉异步那条

            gateway.failAlways(true);

            // 同步执行的调用方就在当前调用栈上,它有权知道失败了。
            // 吞掉异常会让「任务挂了但接口返回 200」
            postJson("/api/invoices/" + id + "/send-now", Map.of())
                    .assertStatus(500);

            gateway.failAlways(false);
            postJson("/api/invoices/" + id + "/send-now", Map.of()).assertOk();
            assertThat(gateway.sent()).containsExactly("ORD-4:250");
        }
    }

    // ================= 重试与失败 =================

    @Nested
    @DisplayName("重试与失败归档")
    class Retrying {

        @Test
        @DisplayName("★ 下游短暂不可用时重试,最终成功")
        void retriesUntilSuccess() {
            gateway.failNextTimes(2);       // 前两次失败,第三次成功

            Long id = createInvoice("ORD-5");
            drainIncludingRetries("mail");

            Invoice invoice = Invoice.query().findOrFail(id);
            assertThat(invoice.status).isEqualTo("sent");
            assertThat(invoice.attempts)
                    .as("tries=3,应当正好用掉三次")
                    .isEqualTo(3);
            assertThat(db.table("failed_jobs").count())
                    .as("最终成功的任务不该留下失败记录")
                    .isZero();
        }

        @Test
        @DisplayName("★ 重试耗尽后进 failed_jobs,并调用 failed() 做补偿")
        void archivesAfterExhaustion() {
            gateway.failAlways(true);

            Long id = createInvoice("ORD-6");
            drainIncludingRetries("mail");

            assertThat(Invoice.query().findOrFail(id).status)
                    .as("failed() 里的业务收尾要真的跑到")
                    .isEqualTo("failed");

            var failed = db.table("failed_jobs").first().orElseThrow();
            assertThat(failed.string("display_name"))
                    .as("displayName 要带上关键参数 —— "
                            + "一排 SendInvoice 没法排查")
                    .contains("SendInvoice(invoice=" + id + ")");
            assertThat(failed.string("exception"))
                    .as("归档的异常要能看到真正的原因与为什么不再重试")
                    .contains("发票服务暂时不可用")
                    .contains("达到上限 3");

            assertThat(Queue.size("mail"))
                    .as("归档后必须从队列里删掉,否则保留超时后会再跑一轮")
                    .isZero();
        }
    }

    // ================= 唯一性 =================

    @Nested
    @DisplayName("唯一性任务")
    class Uniqueness {

        @Test
        @DisplayName("★ 同一张发票连投三次只入队一条")
        void duplicatesAreDropped() {
            Long id = createInvoice("ORD-7");

            // 模拟用户在前端连点 —— 没有唯一性约束的话客户会收到三封邮件
            var second = postJson("/api/invoices/" + id + "/remind",
                    Map.of("after", 0));
            var third = postJson("/api/invoices/" + id + "/remind",
                    Map.of("after", 0));

            second.assertOk().assertJsonPath("job", "deduplicated");
            third.assertOk().assertJsonPath("job", "deduplicated");

            assertThat(Queue.size("mail"))
                    .as("去重要发生在**投递时** —— 执行时去重意味着重复任务"
                            + "已经占了队列空间与一次 pop")
                    .isEqualTo(1);

            drain("mail");
            assertThat(gateway.sent()).hasSize(1);
        }

        @Test
        @DisplayName("★ 前一个跑完后同一张发票能再投")
        void lockIsReleasedAfterProcessing() {
            Long id = createInvoice("ORD-8");
            drain("mail");
            assertThat(gateway.sent()).hasSize(1);

            // 锁必须在任务结束时释放,否则这个 key 会被挡到 TTL 过期
            // (uniqueFor=10 分钟),而那期间的新任务全被静默丢弃
            var again = postJson("/api/invoices/" + id + "/remind", Map.of("after", 0))
                    .assertOk();
            assertThat(again.json().get("job").asText())
                    .as("锁已释放,这次该真的入队")
                    .isNotEqualTo("deduplicated");

            drain("mail");
            assertThat(gateway.sent()).hasSize(2);
        }
    }

    // ================= 链 =================

    @Nested
    @DisplayName("链式任务")
    class Chaining {

        @Test
        @DisplayName("★ 三环按顺序跑完")
        void runsInOrder() {
            Long id = createInvoice("ORD-9");
            db.table("jobs").allowUnconditional().delete();

            postJson("/api/invoices/" + id + "/pipeline", Map.of()).assertOk();

            assertThat(Queue.size("mail"))
                    .as("整条链入队时只占一条记录 —— 剩余环在信封里")
                    .isEqualTo(1);

            drainUntil("mail", () -> "archived".equals(Invoice.query().findOrFail(id).status));

            assertThat(Invoice.query().findOrFail(id).status)
                    .as("标记 → 发送 → 归档,最后停在 archived")
                    .isEqualTo("archived");
            assertThat(gateway.sent()).containsExactly("ORD-9:250");
        }

        @Test
        @DisplayName("★ 中间一环失败时,后续不执行且 catch 回调跑起来")
        void brokenChainTriggersCatch() {
            Long id = createInvoice("ORD-10");
            db.table("jobs").allowUnconditional().delete();

            gateway.failAlways(true);       // 第二环会炸

            postJson("/api/invoices/" + id + "/pipeline", Map.of()).assertOk();
            drainIncludingRetries("mail");

            Invoice invoice = Invoice.query().findOrFail(id);
            assertThat(invoice.status)
                    .as("第三环(归档)不该执行 —— 链的语义是前一个成功才继续")
                    .isEqualTo("broken");
            assertThat(invoice.orderNo)
                    .as("catch 回调要能拿到断在哪一环")
                    .startsWith("broken-at:SendInvoice(invoice=" + id + ")");
        }
    }

    // ================= 邮件 =================

    /**
     * 邮件真的被装配、真的被发出去了。
     *
     * <p>覆盖的是接线:starter 建 MailRenderer/MailManager →
     * 注册驱动 → 装上队列通道 → {@code Mail.to(...).queue(...)}
     * 投进 jobs 表 → worker 取出来真的投递。
     */
    @Nested
    @DisplayName("邮件")
    class Mailing {

        @org.junit.jupiter.api.BeforeEach
        void clearMailbox() {
            mailbox.clear();
        }

        @Test
        @DisplayName("★ 邮件是**入队**发的,不是同步发")
        void mailIsQueuedNotSentInline() {
            createInvoice("ORD-M1");

            // 只跑 SendInvoice 这一个任务 —— 看它入队了什么
            drainOne("mail");

            assertThat(mailbox.count())
                    .as("入队发送 —— SendInvoice 结束时还没真的投递")
                    .isZero();
            assertThat(Queue.size("mail"))
                    .as("starter 把邮件的队列通道接上了,"
                            + "SendRenderedMail 进了 mail 队列")
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("★ worker 取出来之后真的投递了")
        void workerDeliversIt() {
            Long id = createInvoice("ORD-M1b");
            drain("mail");          // 一次 drain 会把两个任务都跑掉

            assertThat(mailbox.sent()).singleElement().satisfies(m -> {
                assertThat(m.subject()).isEqualTo("发票 ORD-M1b 已发送");
                assertThat(m.to()).extracting(net.dobeen.jaravel.mail.Address::email)
                        .containsExactly("customer@example.com");
            });
            assertThat(Invoice.query().findOrFail(id).status).isEqualTo("sent");
        }

        @Test
        @DisplayName("★ 入队时就渲染好了 —— 发票删了邮件照样发得出去")
        void renderedAtDispatchTime() {
            createInvoice("ORD-M2");
            drainOne("mail");       // SendInvoice:渲染 + 入队

            // 把发票删掉 —— 「模型被删了」在「序列化 Mailable」的方案里
            // 会让这封邮件永远发不出去,而失败原因指向「发票不存在」
            db.table("invoices").allowUnconditional().delete();

            drain("mail");          // SendRenderedMail 仍然能发

            assertThat(mailbox.sent()).singleElement().satisfies(m -> {
                assertThat(m.html())
                        .as("Mailable 从不进 payload,所以没有这类失败")
                        .contains("ORD-M2")
                        .contains("250");
            });
        }

        @Test
        @DisplayName("★ 自动生成了纯文本版本")
        void plainTextIsGenerated() {
            createInvoice("ORD-M3");
            drain("mail");

            assertThat(mailbox.sent().get(0).text())
                    .as("只有 HTML 的 multipart 邮件会加垃圾邮件评分,"
                            + "而且客户端会用 HTML 开头生成收件箱摘要")
                    .contains("ORD-M3")
                    .doesNotContain("<p>");
        }

        @Test
        @DisplayName("发件人来自 config/mail.yml 的默认值")
        void defaultFromComesFromConfig() {
            createInvoice("ORD-M4");
            drain("mail");

            assertThat(mailbox.sent().get(0).from().email())
                    .isEqualTo("noreply@example.com");
        }

        @Test
        @DisplayName("tags 与 metadata 一路带到最终消息")
        void tagsAndMetadataSurvive() {
            createInvoice("ORD-M5");
            drain("mail");

            var message = mailbox.sent().get(0);
            assertThat(message.tags()).contains("invoice", "transactional");
            assertThat(message.metadata()).containsKey("invoice_id");
        }
    }

    // ================= 存储 =================

    /**
     * 存储真的被装配了,而且那些安全约束在真实应用里真的生效。
     *
     * <p>覆盖的接线:starter 按 config/filesystems.yml 建磁盘 →
     * 装上 UrlSigner(临时 URL 要它)→ public 磁盘打开可执行类型检查。
     */
    @Nested
    @DisplayName("存储")
    class StorageTests {

        private static final byte[] PNG = {
                (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

        @org.junit.jupiter.api.AfterEach
        void cleanDisk() {
            net.dobeen.jaravel.storage.Storage.stopFaking();
        }

        @Test
        @DisplayName("★ 三个磁盘都按配置建好了")
        void disksAreConfigured() {
            assertThat(disks.registeredDisks())
                    .contains("local", "public", "memory");
            assertThat(disks.defaultDiskName()).isEqualTo("local");
        }

        @Test
        @DisplayName("★ 写了能读回来(真的落到了磁盘上)")
        void roundTrip() {
            var fake = net.dobeen.jaravel.storage.Storage.fake("local");

            net.dobeen.jaravel.storage.Storage.putString("notes/1.txt", "内容");

            fake.assertExists("notes/1.txt").assertContent("notes/1.txt", "内容");
        }

        @Test
        @DisplayName("★ putFile 用随机名,扩展名来自内容嗅探")
        void uploadIsSafeByDefault() {
            var fake = net.dobeen.jaravel.storage.Storage.fake("local");

            // 客户端声称这是 .php,内容其实是 PNG
            String path = net.dobeen.jaravel.storage.Storage.putFile("avatars",
                    net.dobeen.jaravel.storage.Storage.upload(PNG, "evil.php"));

            assertThat(path)
                    .as("扩展名由内容决定,不信客户端给的文件名")
                    .endsWith(".png")
                    .doesNotContain("php");
            fake.assertSingleFileIn("avatars");
        }

        @Test
        @DisplayName("★ public 磁盘拒绝可执行类型 —— 这是启动后真实生效的")
        void publicDiskRejectsExecutables() {
            assertThatThrownBy(() -> net.dobeen.jaravel.storage.Storage.disk("public")
                    .putString("evil.php", "<?php ?>"))
                    .as("这个检查由 config 里的 url/driver 打开 —— "
                            + "接线错了的话它会静默不生效")
                    .isInstanceOf(net.dobeen.jaravel.storage.PathGuard.UnsafePathException.class)
                    .hasMessageContaining("远程代码执行");
        }

        @Test
        @DisplayName("★ 路径穿越被拦")
        void traversalIsBlocked() {
            assertThatThrownBy(() -> net.dobeen.jaravel.storage.Storage
                    .putString("../../escape.txt", "x"))
                    .isInstanceOf(net.dobeen.jaravel.storage.PathGuard.UnsafePathException.class);
        }

        @Test
        @DisplayName("★ 临时 URL 签出来并且**能被校验**")
        void temporaryUrlIsSignedAndVerifiable() {
            String url = net.dobeen.jaravel.storage.Storage.temporaryUrl(
                    "private/report.pdf", java.time.Duration.ofMinutes(15));

            assertThat(url)
                    .as("starter 要把 UrlSigner 与 app.url 都装上")
                    .contains("/storage/temporary")
                    .contains("path=private%2Freport.pdf")
                    .contains("signature=");
            assertThat(signer.isValid(url)).isTrue();
        }

        @Test
        @DisplayName("★ 改了路径的临时 URL 校验失败 —— 否则它是任意文件读取")
        void tamperedTemporaryUrlIsRejected() {
            String url = net.dobeen.jaravel.storage.Storage.temporaryUrl(
                    "private/report.pdf", java.time.Duration.ofMinutes(15));

            String tampered = url.replace("private%2Freport.pdf", "private%2Fsecret.pdf");

            assertThat(signer.isValid(tampered))
                    .as("签名覆盖了整个 URL(含 path 查询参数)—— "
                            + "那是这道边界成立的关键")
                    .isFalse();
        }

        @Test
        @DisplayName("★ 临时 URL 的路由校验签名后才读文件")
        void temporaryUrlRouteChecksSignature() {
            // ⚠ 这个测试**不能用 Storage.fake()** ——
            // 内存驱动的临时 URL 是未签名的占位符(memory://…),
            // 它过不了签名校验。那是一处刻意的 fake-vs-real 差异,
            // 写在 MemoryFilesystem.temporaryUrl 的注释里。
            //
            // 这个坑是写这条测试时当场踩到的:先 fake 再生成临时 URL,
            // 然后那个 URL 过不了校验 —— 而失败消息是「签名无效或已过期」,
            // 与「用了 fake 磁盘」之间没有线索。
            var disk = disks.disk("local");
            disk.putString("private/report.pdf", "机密内容");

            try {
                String url = disk.temporaryUrl("private/report.pdf",
                        java.time.Duration.ofMinutes(15));

                assertThat(new String(
                        temporaryUrls.handle(url, "private/report.pdf", null)))
                        .isEqualTo("机密内容");

                assertThatThrownBy(() -> temporaryUrls.handle(
                        url + "&tampered=1", "private/report.pdf", null))
                        .as("不校验的话这个路由等于一个任意文件读取漏洞")
                        .isInstanceOf(SecurityException.class);
            } finally {
                disk.delete("private/report.pdf");
            }
        }

        @Test
        @DisplayName("未实现的驱动在**用到时**报错,不在启动时")
        void unsupportedDriverFailsLazily() {
            // 这个示例没配 s3,所以拿一个不存在的磁盘名
            assertThatThrownBy(() -> net.dobeen.jaravel.storage.Storage.disk("s3"))
                    .hasMessageContaining("没有名为 \"s3\" 的磁盘");
        }
    }

    // ================= 调度 =================

    /**
     * 计划任务真的被登记、真的能跑。
     *
     * <p>这一组覆盖的是调度的**接线**:starter 收集
     * {@code ScheduleDefinition} → 建 Schedule → 建 Scheduler →
     * 进程内启动。缺任何一段,{@code ConsoleKernel} 都会
     * 「存在但从不运行」。
     *
     * <p>**不等真实时钟** —— 一个 everyFiveMinutes 的任务要等五分钟,
     * 那种测试没人会跑。这里直接调 {@code runDue(时刻)} 与
     * {@code runNow(名字)},把「到点判定」与「真的执行」分开验证。
     */
    @Nested
    @DisplayName("计划任务")
    class Scheduling {

        @org.junit.jupiter.api.BeforeEach
        void resetRuns() {
            app.ConsoleKernel.reset();
        }

        @Test
        @DisplayName("★ ConsoleKernel 里登记的任务真的被 starter 收集了")
        void tasksAreRegistered() {
            assertThat(schedule.tasks())
                    .as("starter 要把 ScheduleDefinition 收上来 —— "
                            + "漏了这一段任务会「存在但从不运行」")
                    .hasSize(3);

            assertThat(schedule.tasks().stream().map(
                    net.dobeen.jaravel.scheduler.ScheduledTask::label))
                    .contains("标记过期发票", "每日提醒", "手动触发");
        }

        @Test
        @DisplayName("★ schedule.yml 的时区被应用了")
        void timezoneComesFromConfig() {
            assertThat(schedule.tasks().get(0).zone().getId())
                    .isEqualTo("Asia/Shanghai");
        }

        @Test
        @DisplayName("★ s.job 登记的任务名字带 (queued) —— 提醒「成功只表示投递成功」")
        void queuedTasksAreMarked() {
            var queued = schedule.tasks().stream()
                    .filter(t -> t.action().name().contains("(queued)"))
                    .toList();

            assertThat(queued).hasSize(1);
        }

        @Test
        @DisplayName("★ 到点时真的执行 —— 并且改了数据库")
        void dueTaskRunsAndTouchesTheDatabase() {
            createInvoice("ORD-S1");
            db.table("jobs").allowUnconditional().delete();

            // 周五 10:00(上海)—— everyFiveMinutes + between 08:00-22:00 + weekdays
            var friday = java.time.ZonedDateTime.parse("2026-10-30T10:00:00+08:00");
            var executed = scheduler.runDue(friday);

            assertThat(executed.stream().map(
                    net.dobeen.jaravel.scheduler.ScheduledTask::label))
                    .containsExactly("标记过期发票");

            assertThat(app.ConsoleKernel.runs())
                    .as("断言任务的**结果**而不是日志 —— "
                            + "日志分不清「跑了两次」与「一次打了两条」")
                    .containsExactly("mark-stale:1");

            assertThat(Invoice.query().where(Invoice_.status, "stale").count())
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("★ 约束挡住时不执行(周六)")
        void weekendIsSkipped() {
            var saturday = java.time.ZonedDateTime.parse("2026-10-31T10:00:00+08:00");

            assertThat(scheduler.runDue(saturday)).isEmpty();
            assertThat(app.ConsoleKernel.runs()).isEmpty();
        }

        @Test
        @DisplayName("★ 约束挡住时不执行(工作日但在时间窗之外)")
        void outsideWindowIsSkipped() {
            var friday = java.time.ZonedDateTime.parse("2026-10-30T23:00:00+08:00");

            assertThat(scheduler.runDue(friday)).isEmpty();
        }

        @Test
        @DisplayName("★ s.job 的任务到点时**投进队列**,不在调度线程里跑")
        void scheduledJobIsQueued() {
            db.table("jobs").allowUnconditional().delete();

            var threeAm = java.time.ZonedDateTime.parse("2026-10-30T03:00:00+08:00");
            scheduler.runDue(threeAm);

            assertThat(app.ConsoleKernel.runs())
                    .as("它该在 worker 里跑,不在这里")
                    .isEmpty();
            assertThat(Queue.size("mail"))
                    .as("s.job 只保证入队")
                    .isEqualTo(1);

            drain("mail");
            assertThat(app.ConsoleKernel.runs()).containsExactly("nightly-reminder");
        }

        @Test
        @DisplayName("★ runNow 绕过 cron 与约束")
        void runNowBypassesEverything() {
            assertThat(scheduler.runNow("手动触发")).isPresent();

            assertThat(app.ConsoleKernel.runs())
                    .as("这个任务是 yearly + when(false) —— 正常路径永远不会跑")
                    .containsExactly("manual");
        }

        @Test
        @DisplayName("schedule:list 的信息完整")
        void listIsUsable() {
            var entries = scheduler.list(java.time.ZonedDateTime.now());

            assertThat(entries).hasSize(3);
            assertThat(entries.get(0).cron()).isEqualTo("*/5 * * * *");
            assertThat(entries.get(0).timezone()).isEqualTo("Asia/Shanghai");
            assertThat(entries.get(0).nextRunIsOptimistic())
                    .as("它有约束,所以按 cron 算的下次运行时间是乐观估计")
                    .isTrue();
            assertThat(entries.get(0).constraints())
                    .contains("仅 08:00–22:00", "仅工作日");
        }
    }

    // ================= 批 =================

    @Nested
    @DisplayName("批量任务")
    class Batching {

        @Test
        @DisplayName("★ 全部完成后汇总回调跑一次,且能拿到批次")
        void batchCompletes() {
            for (int i = 1; i <= 4; i++) createInvoice("ORD-B" + i);
            db.table("jobs").allowUnconditional().delete();

            var response = postJson("/api/statements", Map.of()).assertOk();
            String batchId = response.json().get("batch").asText();
            assertThat(response.json().get("total").asInt()).isEqualTo(4);

            // 进度接口在跑之前是 0
            getJson("/api/batches/" + batchId).assertOk()
                    .assertJsonPath("processed", 0)
                    .assertJsonPath("finished", false);

            // 回调由「最后一个任务完成」时投递;单次 drain 可能在投递
            // 可见之前就退出,这里等到两个回调都被处理(有界)。
            drainUntil("reports", () -> ledger.countStartingWith("then:") > 0
                    && ledger.countStartingWith("finally:") > 0);

            assertThat(Invoice.query().where(Invoice_.status, "stated").count())
                    .isEqualTo(4);

            getJson("/api/batches/" + batchId).assertOk()
                    .assertJsonPath("processed", 4)
                    .assertJsonPath("failed", 0)
                    .assertJsonPath("finished", true);

            assertThat(ledger.countStartingWith("then:"))
                    .as("「给所有人发汇总邮件」的回调跑两遍是用户可见的事故")
                    .isEqualTo(1);
            assertThat(ledger.entries())
                    .as("现场:%s", batchDiagnostics(batchId))
                    .contains("then:4/4:失败0", "finally:4/4:失败0");
        }

        @Test
        @DisplayName("★ allowFailures 下一个失败不影响其余的")
        void failureDoesNotStopTheRest() {
            Long doomed = createInvoice("ORD-C1");
            createInvoice("ORD-C2");
            createInvoice("ORD-C3");
            db.table("jobs").allowUnconditional().delete();

            postJson("/api/statements", Map.of()).assertOk();

            // 投递之后把一张发票删掉 —— 这是「任务只存 id」的真实代价,
            // 也是批处理里最常见的一种失败
            db.table("invoices").where("id", doomed).delete();

            // finally 回调在最后一个有结果的任务之后投递,同样要等它可见。
            drainUntil("reports", () -> ledger.countStartingWith("finally:") > 0);

            assertThat(Invoice.query().where(Invoice_.status, "stated").count())
                    .as("其余两张照常处理")
                    .isEqualTo(2);
            assertThat(db.table("failed_jobs").count()).isEqualTo(1);

            assertThat(ledger.countStartingWith("then:"))
                    .as("有失败时不投 then —— 它的语义是「全部成功」")
                    .isZero();
            assertThat(ledger.countStartingWith("finally:"))
                    .as("finally 的语义是「全部有结果」,无论成败")
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("★ 取消后未出队的任务被跳过")
        void cancelSkipsPending() {
            for (int i = 1; i <= 3; i++) createInvoice("ORD-D" + i);
            db.table("jobs").allowUnconditional().delete();

            String batchId = postJson("/api/statements", Map.of())
                    .assertOk().json().get("batch").asText();

            deleteJson("/api/batches/" + batchId).assertOk();

            // 用「跑到空为止」的版本:单次 drain 的 stopWhenEmpty 在高负载下
            // 可能因为一次 pop 失败/调度延迟提前返回,留下一两条已取消的任务。
            // 这不是取消路径的语义问题 —— 再取一次它们会被删掉;
            // 而断言「要删掉」仍然有效。
            drainIncludingRetries("reports");

            assertThat(Invoice.query().where(Invoice_.status, "stated").count())
                    .as("取消的作用点是出队时")
                    .isZero();
            assertThat(Queue.size("reports"))
                    .as("跳过的任务要被删掉,否则会反复出队反复跳过")
                    .isZero();
        }

        @Test
        @DisplayName("★ 八个任务的批次里,汇总回调仍然只跑一次")
        void callbackFiresOnceForManyJobs() {
            for (int i = 1; i <= 8; i++) createInvoice("ORD-E" + i);
            db.table("jobs").allowUnconditional().delete();

            String batchId = postJson("/api/statements", Map.of())
                    .assertOk().json().get("batch").asText();

            // 前置条件钉在这里,而不是留给最后那条断言去暴露:
            // 批次是按 invoices 表建的,8 张发票 → 8 个任务。
            // 若这里就不是 8,问题在建批次之前(上一个测试的残留、
            // 某个 POST 没落库),与回调逻辑无关。
            assertThat(Queue.findBatch(batchId).orElseThrow().totalJobs())
                    .as("现场:%s", batchDiagnostics(batchId))
                    .isEqualTo(8);

            drainUntil("reports", () -> ledger.countStartingWith("then:") > 0);

            // ★ 失败时把现场带上。这条测试在本机重负载下偶发
            // (CI 上没出现过):then 停在 0。而「then 没触发」有三种
            // 完全不同的原因 —— 队列还没跑完、某个任务最终失败了
            // (then 的语义是「全部成功」,有失败就永不触发)、
            // 或者回调投到了别的队列。只断言 then==1 的话,这三者
            // 的失败消息一模一样:expected 1 but was 0。
            assertThat(ledger.countStartingWith("then:"))
                    .as("then 回调应恰好一次。现场:%s", batchDiagnostics(batchId))
                    .isEqualTo(1);
            assertThat(Queue.findBatch(batchId).orElseThrow().succeededJobs())
                    .as("现场:%s", batchDiagnostics(batchId))
                    .isEqualTo(8);
        }

        /*
         * ⚠ 这里**没有**一条「并发 worker 下回调只跑一次」的测试,
         * 而那个保证恰恰是批处理里最重要的一条。原因值得写清:
         *
         * 这个示例用的是 SQLite 的**共享缓存内存库**,而它根本无法
         * 可靠地并发写 —— 多个 worker 同时更新 job_batches 会撞上
         * SQLITE_LOCKED_SHAREDCACHE。框架为此加了有界重试
         * (锁竞争在 MySQL 上也会发生:死锁检测会随机挑牺牲者),
         * 但那个预算不是为「一个完全不支持并发写的数据库」设计的。
         *
         * 并发度 8 与 4 都试过,两者都**偶发失败**。
         *
         * 保留一个已知 flaky 的测试比没有更糟 —— 它训练人忽略红色,
         * 而那会让它本来要抓的问题也一起被忽略。这个项目已经为此
         * 修过两个 flaky 测试(见 QueueTest 与 QueueWorkerTest 里
         * 关于毫秒精度的那两处注释)。
         *
         * 那个保证在 **jaravel-queue 的 ChainBatchTest
         * .concurrentCompletionStillFiresOnce** 里被**确定性地**覆盖:
         * 那里用一条共享的 JDBC 连接,写入被串行化,于是 6 路并发
         * 能稳定跑。它测的是 markFinished 的条件 UPDATE 本身 ——
         * 而那正是这个保证的实现所在。
         *
         * 这条测试(本示例)的职责是「批处理在真实的 Spring 接线下
         * 能跑通」,上面那条已经说明了这一点。
         */
    }

    // ================= v0.4 验收第 1 条 =================

    /**
     * ★ **「下单 → 异步发票 → 邮件 + 站内通知」整条走通**。
     *
     * <p>docs/17 的 v0.4 验收第 1 条就是这句话。
     *
     * <h2>为何单独开一组,而不是「上面那些加起来就是它」</h2>
     * <p>因为那些加起来**不是**它。补这组测试之前,这个示例里
     * 「站内通知」的覆盖是**零** —— grep 不到一处。通知那一半在
     * {@code examples/auth} 里单独测过,但没有任何一条测试把两个出口
     * 接在**同一条流程**上。
     *
     * <p>而「各自都对、接起来不对」正是这个项目里最常见的缺陷类型
     * (v0.3 与 v0.4 一共修掉 14 个,每一个都是接线)。
     * 这条流程要穿过:HTTP 请求 → 模型写入 → 投递 → worker 线程 →
     * 任务里又入队一封邮件 → 通知系统 → database 渠道 →
     * notifications 表。任一环的装配没接上,这条测试就红。
     */
    @Nested
    @DisplayName("v0.4 验收第 1 条:下单 → 异步发票 → 邮件 + 站内通知")
    class OrderToMailAndNotification {

        private static final String EMAIL = "lin@example.com";

        /** 下一单,带客户 */
        private Long placeOrder(String orderNo) {
            var response = postJson("/api/invoices", Map.of(
                    "order_no", orderNo,
                    "amount", 250,
                    "customer_email", EMAIL,
                    "customer_name", "小林"));
            response.assertOk();

            assertThat(response.json().get("customer_id"))
                    .as("接口应该把认下的客户回给调用方")
                    .isNotNull();
            return response.json().get("id").asLong();
        }

        private long customerId() {
            return ((Number) db.table("customers").where("email", EMAIL)
                    .first().orElseThrow().get("id")).longValue();
        }

        @Test
        @DisplayName("★ 一次下单之后:发票已发、邮箱有信、站内通知有行")
        void wholeFlow() {
            mailbox.clear();

            Long invoiceId = placeOrder("ORD-FLOW-1");

            // ① 投递之后、worker 跑之前:三样都还没发生
            assertThat(db.table("invoices").where("id", invoiceId)
                    .first().orElseThrow().string("status"))
                    .as("接口只投递 —— 活儿留给 worker")
                    .isEqualTo("pending");
            assertThat(mailbox.count()).isZero();
            assertThat(db.table("notifications").count()).isZero();

            // ② 先只跑**一个**任务 —— 也就是 SendInvoice 本身。
            //
            // 用 drainOne 而不是 drain:SendInvoice 会在队列里**又入队**
            // 一封渲染好的邮件,而那封邮件进的也是 mail 队列
            // (starter 把邮件的队列通道接到了 mail 上)。
            // drain 的 worker 在队列排空后会再取一次,于是两个任务
            // 会在同一次 drain 里跑完 —— 那样「邮件是入队发的」
            // 这件事就看不见了。
            //
            // ⚠ 写这条测试时我又按错的直觉写了一遍(以为邮件进
            // default 队列,于是断言 drain("mail") 之后邮箱是空的)。
            // drainOne 的 javadoc 里记着前两次 —— 这是第三次。
            drainOne("mail");

            assertThat(mailbox.count())
                    .as("SendInvoice 结束时邮件只是**入队**了,还没投递")
                    .isZero();
            assertThat(Queue.size("mail"))
                    .as("渲染好的那封邮件在 mail 队列里等着")
                    .isEqualTo(1);

            // 再把剩下的跑完
            drain("mail");

            // ③ 结果逐项到位
            assertThat(db.table("invoices").where("id", invoiceId)
                    .first().orElseThrow().string("status"))
                    .as("发票应该已发出")
                    .isEqualTo("sent");
            assertThat(gateway.sent())
                    .as("下游网关真的被调了")
                    .hasSize(1);

            assertThat(db.table("notifications").count())
                    .as("""
                            ★ 站内通知没落库。
                              这是验收第 1 条里「站内通知」那一半的落点。
                              可能原因:NotificationManager 没装、
                              database 渠道没注册、Customer 没实现 Notifiable。""")
                    .isEqualTo(1);

            var notification = db.table("notifications").first().orElseThrow();
            assertThat(notification.string("type")).isEqualTo("InvoiceReady");
            assertThat(notification.string("notifiable_type")).isEqualTo("Customer");
            assertThat(notification.string("data"))
                    .as("通知的内容要带着当时的单号与金额")
                    .contains("ORD-FLOW-1")
                    .contains("250");
            assertThat(notification.get("read_at"))
                    .as("新通知是未读的")
                    .isNull();

            // ④ 邮件也投递了
            assertThat(mailbox.sent()).singleElement().satisfies(message -> {
                assertThat(message.to().get(0).email())
                        .as("收件人是发票所属客户,不是写死的示例地址")
                        .isEqualTo(EMAIL);
                assertThat(message.html()).contains("ORD-FLOW-1");
            });
        }

        @Test
        @DisplayName("★ 站内通知寄在**客户**名下,不是发票名下")
        void notificationBelongsToTheCustomer() {
            Long invoiceId = placeOrder("ORD-FLOW-2");
            drain("mail");

            assertThat(db.table("notifications").first().orElseThrow()
                    .string("notifiable_id"))
                    .as("""
                            notifiable_id 要指向客户。
                              让 Invoice 自己实现 Notifiable 在语义上是错的 ——
                              通知属于客户,不属于那张发票,而一个语义上
                              错的示例会被照抄。
                              (发票 id 是 %s,客户 id 是 %s)""",
                            invoiceId, customerId())
                    .isEqualTo(String.valueOf(customerId()));
        }

        @Test
        @DisplayName("★ 没带客户的发票只走邮件,不报错")
        void invoiceWithoutCustomerStillWorks() {
            mailbox.clear();

            // 走原来的路径(不传 customer_email)
            Long invoiceId = createInvoice("ORD-FLOW-3");
            drain("mail");

            assertThat(db.table("invoices").where("id", invoiceId)
                    .first().orElseThrow().string("status")).isEqualTo("sent");
            assertThat(mailbox.count()).isEqualTo(1);
            assertThat(db.table("notifications").count())
                    .as("没有客户就没有收件人 —— 跳过而不是报错。"
                            + "这也是上面那些只关心队列本身的测试能继续跑的原因")
                    .isZero();
        }

        @Test
        @DisplayName("★ 站内通知的失败不会让整个任务重试")
        void notificationFailureDoesNotRetryTheJob() {
            mailbox.clear();
            placeOrder("ORD-FLOW-4");

            // 把客户删掉 —— 任务执行时 find 会拿到 empty。
            //
            // 这模拟的是「通知那一步出了问题」。它必须**不影响**
            // 这个任务:重试会再发一封发票邮件,于是客户因为
            // 一条站内通知的失败收到了两封发票
            db.table("customers").where("email", EMAIL).delete();

            drain("mail");

            var invoice = db.table("invoices")
                    .where("order_no", "ORD-FLOW-4").first().orElseThrow();
            assertThat(invoice.string("status"))
                    .as("发票照样发出去了")
                    .isEqualTo("sent");
            assertThat(invoice.get("attempts"))
                    .as("只尝试了一次 —— 通知那一步的问题不该触发重试")
                    .isEqualTo(1);
            assertThat(mailbox.count())
                    .as("★ 只有一封发票邮件。重试的话这里会是两封")
                    .isEqualTo(1);
            assertThat(db.table("failed_jobs").count()).isZero();
        }
    }

    // ================= fake(docs/14 §4) =================

    @Nested
    @DisplayName("Queue.fake")
    class Faking {

        @Test
        @DisplayName("★ fake 之后接口照常 200,但队列表里一条也没有")
        void fakeInterceptsRealDispatch() {
            var fake = Queue.fake();

            Long id = createInvoice("ORD-FAKE-1");

            assertThat(db.table("jobs").count())
                    .as("fake 要在序列化与入队之前拦下 —— 表里不该有行")
                    .isZero();
            assertThat(Queue.size("mail")).isZero();

            fake.assertPushed(app.jobs.SendInvoice.class);
            fake.assertPushedOnQueue("mail", app.jobs.SendInvoice.class);
            fake.assertPushedCount(1);
            assertThat(Invoice.query().findOrFail(id).status)
                    .as("业务数据照常落库 —— fake 只拦队列")
                    .isEqualTo("pending");
        }

        @Test
        @DisplayName("★ 断言写在任务对象上,而不是 payload 的 JSON 上")
        void assertsOnTheJobInstance() {
            var fake = Queue.fake();

            Long id = createInvoice("ORD-FAKE-2");

            fake.assertPushed(app.jobs.SendInvoice.class,
                    job -> job.invoiceId().equals(id));
        }

        @Test
        @DisplayName("链与批在真实上下文里也被拦下")
        void chainsAndBatchesAreFakedToo() {
            Long id = createInvoice("ORD-FAKE-3");
            db.table("jobs").allowUnconditional().delete();

            var fake = Queue.fake();
            postJson("/api/invoices/" + id + "/pipeline", Map.of()).assertOk();
            postJson("/api/statements", Map.of()).assertOk();

            assertThat(db.table("jobs").count()).isZero();
            fake.assertChained(java.util.List.of(
                    app.jobs.MarkInvoiceReady.class,
                    app.jobs.SendInvoice.class,
                    app.jobs.ArchiveInvoice.class));
            fake.assertBatched(b -> b.jobs().size() == 1 && b.allowsFailures());
        }

        @Test
        @DisplayName("★ fake 不会漏进下一个测试 —— 基类每个测试前退出 fake 模式")
        void fakeDoesNotLeakIntoTheNextTest() {
            // 上一条测试里装的 fake 若留着,这里的投递会被静默吞掉,
            // 症状是「队列是空的」且毫无线索。StaticBindings 在
            // @BeforeEach 里 stopFaking(),这条测试钉住它。
            assertThat(Queue.isFaking()).isFalse();

            createInvoice("ORD-FAKE-4");

            assertThat(Queue.size("mail")).isEqualTo(1);
        }
    }
}
