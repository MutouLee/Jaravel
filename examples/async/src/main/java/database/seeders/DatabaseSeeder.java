package database.seeders;

import app.models.Customer;
import app.models.Invoice;
import app.models.Invoice_;
import net.dobeen.jaravel.migration.Seeder;

/**
 * 演示客户与发票。按数量判重 —— 第二次启动不会重复插入。
 */
public class DatabaseSeeder implements Seeder {

    @Override
    public void run() {
        if (Invoice.query().count() > 0) return;

        Customer acme = customer("Acme", "billing@acme.test");
        Customer globex = customer("Globex", "billing@globex.test");

        invoice(acme, "INV-2026-001", 250);
        invoice(acme, "INV-2026-002", 480);
        invoice(globex, "INV-2026-003", 120);
    }

    private Customer customer(String name, String email) {
        Customer customer = new Customer();
        customer.name = name;
        customer.email = email;
        customer.save();
        return customer;
    }

    private void invoice(Customer customer, String orderNo, int amount) {
        Invoice invoice = new Invoice();
        invoice.orderNo = orderNo;
        invoice.amount = amount;
        invoice.status = "pending";
        invoice.customerId = customer.id;
        invoice.save();
    }
}
