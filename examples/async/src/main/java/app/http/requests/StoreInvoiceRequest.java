package app.http.requests;

import java.util.Map;

import net.dobeen.jaravel.validation.FormRequest;

/**
 * 建发票的请求。此前控制器直接从 Map 里取字符串 —— 非法金额会一路
 * 走到数据库或 `Integer.parseInt` 的 500。现在校验在入口完成。
 */
public class StoreInvoiceRequest extends FormRequest {

    @Override
    public Map<String, String> rules() {
        return Map.of(
                "order_no", "nullable|string|max:100",
                "amount", "nullable|integer|min:1|max:100000000",
                "customer_email", "nullable|email|max:200",
                "customer_name", "nullable|string|max:80");
    }

    @Override
    public Map<String, String> attributes() {
        return Map.of("amount", "金额", "customer_email", "客户邮箱");
    }

    @Override
    protected void prepareForValidation() {
        if (input("order_no") == null) {
            merge("order_no", "ORD-" + System.nanoTime());
        }
    }

    public String orderNo() { return validated().string("order_no"); }

    public int amount() { return validated().integer("amount", 100); }

    public String customerEmail() {
        return validated().stringOptional("customer_email").orElse(null);
    }

    public String customerName() { return validated().string("customer_name", "客户"); }
}
