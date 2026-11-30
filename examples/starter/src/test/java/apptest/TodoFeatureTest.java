package apptest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import app.models.Todo;
import database.seeders.DatabaseSeeder;
import net.dobeen.jaravel.testing.FeatureTest;

/**
 * 页面链路的验收:CSRF、flash、校验、编辑、筛选与幂等种子。
 */
class TodoFeatureTest extends FeatureTest {

    private Todo todo(String title, boolean done) {
        Todo todo = new Todo();
        todo.title = title;
        todo.done = done;
        todo.save();
        return todo;
    }

    @Test
    @DisplayName("创建成功:重定向、flash 与数据库都到位")
    void createsTodo() {
        post("/todos", Map.of("title", "买牛奶"))
                .assertRedirect("/")
                .assertSessionHas("status", "已添加");

        assertDatabaseHas("todos", Map.of("title", "买牛奶"));
    }

    @Test
    @DisplayName("★ 校验失败回跳并带错误 —— 这正是当初缺 web 中间件时坏掉的那条")
    void validationRedirectsBack() {
        from("/").post("/todos", Map.of("title", ""))
                .assertRedirect("/")
                .assertSessionHasErrors("title");

        assertThat(Todo.query().count()).isZero();
    }

    @Test
    @DisplayName("POST 没有 CSRF 令牌时 419")
    void csrfIsEnforced() {
        withoutCsrfToken().post("/todos", Map.of("title", "没有令牌"))
                .assertStatus(419);

        assertThat(Todo.query().count()).isZero();
    }

    @Test
    @DisplayName("编辑页与 PUT 更新")
    void editsTodo() {
        Todo todo = todo("旧标题", false);

        get("/todos/" + todo.id + "/edit").assertOk().assertSee("旧标题");

        from("/todos/" + todo.id + "/edit")
                .put("/todos/" + todo.id, Map.of("title", "新标题"))
                .assertRedirect("/")
                .assertSessionHas("status", "已更新");

        assertThat(Todo.findOrFail(todo.id).title).isEqualTo("新标题");
    }

    @Test
    @DisplayName("切换完成与删除")
    void togglesAndDeletes() {
        Todo todo = todo("可切换", false);

        post("/todos/" + todo.id + "/toggle").assertRedirect("/");
        assertThat(Todo.findOrFail(todo.id).done).isTrue();

        post("/todos/" + todo.id + "/delete").assertRedirect("/");
        assertThat(Todo.query().count()).isZero();
    }

    @Test
    @DisplayName("?filter=active|done 只显示对应项")
    void filters() {
        todo("待办项", false);
        todo("已完成项", true);

        get("/?filter=active").assertOk()
                .assertSee("待办项")
                .assertDontSee("已完成项");

        get("/?filter=done").assertOk()
                .assertSee("已完成项")
                .assertDontSee("待办项");
    }

    @Test
    @DisplayName("Seeder 幂等:运行两次仍然只有 3 条")
    void seederIsIdempotent() {
        new DatabaseSeeder().run();
        new DatabaseSeeder().run();

        assertThat(Todo.query().count()).isEqualTo(3);
    }
}
