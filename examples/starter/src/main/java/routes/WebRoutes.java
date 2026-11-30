package routes;

import org.springframework.stereotype.Component;

import app.http.controllers.TodoController;
import net.dobeen.jaravel.routing.RouteDefinition;
import net.dobeen.jaravel.routing.Router;

/**
 * 路由定义。
 *
 * <p>控制器用**方法引用**,因此重命名 {@code TodoController#toggle} 时
 * 这里会编译失败 —— Laravel 的 {@code 'TodoController@toggle'} 字符串做不到。
 */
@Component
public class WebRoutes implements RouteDefinition {

    @Override
    public void define(Router r) {
        // 页面路由挂 web 组:StartSession + VerifyCsrfToken。
        // 没有它会话不会建立,flash 静默丢失、POST 也没有 CSRF 防护。
        r.prefix("").middleware("web").group(web -> {
            web.get("/", TodoController::index).name("todos.index");

            web.post("/todos", TodoController::store).name("todos.store");
            web.get("/todos/{id}/edit", TodoController::edit)
               .whereNumber("id").name("todos.edit");
            web.put("/todos/{id}", TodoController::update)
               .whereNumber("id").name("todos.update");
            web.post("/todos/{id}/toggle", TodoController::toggle)
               .whereNumber("id").name("todos.toggle");
            web.post("/todos/{id}/delete", TodoController::destroy)
               .whereNumber("id").name("todos.destroy");

            // 直出视图,无需控制器
            web.view("/about", "todos.about");
        });

        // 无状态 JSON 接口:api 组不含会话,因此不在这里用 flash。
        r.prefix("/api").group(api -> {
            api.get("/todos", TodoController::apiIndex).name("api.todos.index");
            api.get("/todos/{id}", TodoController::apiShow)
               .whereNumber("id").name("api.todos.show");
        });
    }
}
