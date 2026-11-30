package apptest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import app.models.Customer;
import app.models.Invoice;
import database.seeders.DatabaseSeeder;
import net.dobeen.jaravel.testing.FeatureTest;

/**
 * 演示数据与入口校验。队列本身的行为在 QueueFeatureTest 里。
 */
class AsyncDemoTest extends FeatureTest {

    @Test
    @DisplayName("Seeder 幂等:客户 2 个、发票 3 张")
    void seederIsIdempotent() {
        new DatabaseSeeder().run();
        new DatabaseSeeder().run();

        assertThat(Customer.query().count()).isEqualTo(2);
        assertThat(Invoice.query().count()).isEqualTo(3);
    }

    @Test
    @DisplayName("非法金额在入口被 422 拦下,不会走到数据库")
    void invalidAmountIsRejected() {
        postJson("/api/invoices", Map.of("amount", -1))
                .assertStatus(422)
                .assertJsonPath("errors.amount.0", "金额 不能小于 1。");

        assertThat(Invoice.query().count()).isZero();
    }
}
