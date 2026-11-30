package apptest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import app.models.Customer;
import app.models.Invoice;
import database.seeders.DatabaseSeeder;
import net.dobeen.jaravel.database.Connection;
import net.dobeen.jaravel.testing.FeatureTest;

/**
 * 演示数据与入口校验。队列本身的行为在 QueueFeatureTest 里。
 */
class AsyncDemoTest extends FeatureTest {

    @Autowired Connection db;

    @Test
    @DisplayName("Seeder 幂等:客户 2 个、发票 3 张")
    void seederIsIdempotent() {
        // QueueFeatureTest 标了 @WithoutRollback,会留下自己的发票;
        // 而 Seeder 的判重条件是「已有发票就跳过」。先清掉它才能独立断言。
        // 全表删除要显式 allowUnconditional —— 这是框架防止误删的闸门。
        db.table("invoices").allowUnconditional().delete();
        db.table("customers").allowUnconditional().delete();

        new DatabaseSeeder().run();
        new DatabaseSeeder().run();

        assertThat(Customer.query().count()).isEqualTo(2);
        assertThat(Invoice.query().count()).isEqualTo(3);
    }

    @Test
    @DisplayName("非法金额在入口被 422 拦下,不会新增发票")
    void invalidAmountIsRejected() {
        // 不假设库是空的:同一模块里还有不回滚的队列测试。
        long before = Invoice.query().count();

        postJson("/api/invoices", Map.of("amount", -1))
                .assertStatus(422)
                .assertJsonPath("errors.amount.0", "金额 不能小于 1。");

        assertThat(Invoice.query().count()).isEqualTo(before);
    }
}
