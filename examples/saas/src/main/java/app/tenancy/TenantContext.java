package app.tenancy;

import java.util.Optional;

import app.models.Tenant;
import net.dobeen.jaravel.core.context.ExecutionScope;

/**
 * 应用自己的租户上下文。
 *
 * <p>核心不提供 Tenancy 类(ADR-016)。这里用 {@link ExecutionScope}
 * 的自由属性绑定本次请求的租户 —— 作用域退出时属性自然消失,
 * 不会串到下一个请求。
 */
public final class TenantContext {

    private static final String KEY = "tenant";

    private TenantContext() {
    }

    public static void set(Tenant tenant) {
        ExecutionScope.current().put(KEY, tenant);
    }

    public static Optional<Tenant> current() {
        return ExecutionScope.tryCurrent()
                .flatMap(scope -> scope.attribute(KEY, Tenant.class));
    }

    /**
     * fail-closed:没有租户上下文就报错,而不是返回一个不过滤的查询。
     * 队列 / 控制台等没有租户上下文的路径会因此显式失败。
     */
    public static Tenant require() {
        return current().orElseThrow(() -> new IllegalStateException("""
                当前没有租户上下文。
                  Project / Issue 的 GlobalScope 刻意 fail-closed ——
                  没有租户时返回全部数据是数据泄露,不是便利。
                  在请求里请使用 X-Tenant 头;后台任务请显式
                  withoutGlobalScope("tenant") 并自己校验租户。"""));
    }
}
