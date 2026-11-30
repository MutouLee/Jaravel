package routes;

import org.springframework.stereotype.Component;

import app.http.controllers.IssueController;
import app.http.controllers.ProjectController;
import app.http.controllers.TenantController;
import net.dobeen.jaravel.routing.RouteDefinition;
import net.dobeen.jaravel.routing.Router;

/**
 * SaaS issue tracker 的 API。
 *
 * <p>除租户列表外都挂 {@code tenant};租户由 {@code X-Tenant} 头解析。
 * 路径参数用显式 id + 控制器内查询,而不是隐式模型绑定 ——
 * 绑定发生在 {@code SubstituteBindings},而自定义 tenant 中间件不在
 * DefaultKernel 的优先级表里,顺序无法保证。显式查询确保租户上下文
 * 已经建立之后才碰数据库。
 */
@Component
public class ApiRoutes implements RouteDefinition {

    @Override
    public void define(Router r) {
        r.prefix("/api").middleware("api").group(api -> {
            // 发现租户:不需要租户头,便于试用时找到可用的 X-Tenant
            api.get("/tenants", TenantController::index).name("api.tenants.index");

            api.get("/projects", ProjectController::index)
               .middleware("tenant").name("api.projects.index");
            api.post("/projects", ProjectController::store)
               .middleware("tenant").name("api.projects.store");
            api.get("/projects/{id}", ProjectController::show)
               .whereNumber("id").middleware("tenant").name("api.projects.show");

            api.get("/projects/{projectId}/issues", IssueController::index)
               .whereNumber("projectId").middleware("tenant").name("api.issues.index");
            api.post("/projects/{projectId}/issues", IssueController::store)
               .whereNumber("projectId").middleware("tenant").name("api.issues.store");

            api.patch("/issues/{id}", IssueController::update)
               .whereNumber("id").middleware("tenant").name("api.issues.update");
        });
    }
}
