package routes;

import org.springframework.stereotype.Component;

import app.http.controllers.AuthController;
import app.http.controllers.BookmarkController;
import net.dobeen.jaravel.routing.RouteDefinition;
import net.dobeen.jaravel.routing.Router;

/**
 * 无状态 JSON API。
 *
 * <p>登录接口是公开的;其余接口挂 {@code auth:api}(Bearer token)或
 * {@code auth:jwt}。{@code api} 组不含 StartSession —— API 不该下发会话 cookie。
 */
@Component
public class ApiRoutes implements RouteDefinition {

    @Override
    public void define(Router r) {
        r.prefix("/api").middleware("api").group(api -> {
            // 凭据换令牌
            api.post("/auth/token", AuthController::token)
               .middleware("throttle:60,1").name("auth.token");
            api.post("/auth/jwt", AuthController::jwt)
               .middleware("throttle:60,1").name("auth.jwt");

            // 两种 guard 各自的身份入口
            api.get("/me", AuthController::me).middleware("auth:api").name("me");
            api.get("/me/jwt", AuthController::meJwt).middleware("auth:jwt").name("me.jwt");

            // 限流演示:2 次/分钟
            api.get("/ping", BookmarkController::ping)
               .middleware("throttle:2,1").name("ping");

            // 内容协商放在 {id} 之前
            api.get("/bookmarks/formats", BookmarkController::formats)
               .middleware("auth:api").name("bookmarks.formats");

            api.get("/bookmarks", BookmarkController::index)
               .middleware("auth:api").name("bookmarks.index");
            api.post("/bookmarks", BookmarkController::store)
               .middleware("auth:api").name("bookmarks.store");
            api.post("/bookmarks/idempotent", BookmarkController::duplicate)
               .middleware("auth:api", "idempotent").name("bookmarks.idempotent");

            api.get("/bookmarks/{id}", BookmarkController::show)
               .whereNumber("id").middleware("auth:api").name("bookmarks.show");
            api.put("/bookmarks/{id}", BookmarkController::update)
               .whereNumber("id").middleware("auth:api").name("bookmarks.update");
            api.patch("/bookmarks/{id}", BookmarkController::update)
               .whereNumber("id").middleware("auth:api").name("bookmarks.patch");
            api.delete("/bookmarks/{id}", BookmarkController::destroy)
               .whereNumber("id").middleware("auth:api").name("bookmarks.destroy");
        });
    }
}
