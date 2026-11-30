package app.http.controllers;

import org.springframework.stereotype.Component;

import app.http.requests.TodoRequest;
import app.models.Todo;
import net.dobeen.jaravel.http.Redirect;
import net.dobeen.jaravel.http.Request;
import net.dobeen.jaravel.http.Response;
import net.dobeen.jaravel.http.View;
import net.dobeen.jaravel.session.Session;

/**
 * Todo 控制器。
 *
 * <p>所有页面路由都挂在 {@code web} 组(会话 + CSRF);表单里有 {@code @csrf},
 * flash 消息由 {@code index} 读会话后传给模板。
 */
@Component
public class TodoController {

    /** GET / —— 支持 ?filter=active|done */
    public View index(Request request) {
        String filter = String.valueOf(request.input("filter", "all"));

        var query = Todo.query();
        switch (filter) {
            case "active" -> query.whereDone(false);
            case "done"   -> query.whereDone(true);
            default       -> { /* all */ }
        }

        // View.data 不允许 null 值(响应层用 Map.copyOf),没有 flash 时给空串。
        String status = Session.tryCurrent()
                .flatMap(session -> session.get("status"))
                .map(String::valueOf)
                .orElse("");

        return View.of("todos.index")
                .with("todos", query.orderByKeyDesc().get().toList())
                .with("pending", Todo.query().whereDone(false).count())
                .with("filter", filter)
                .with("status", status);
    }

    /** GET /todos/{id}/edit */
    public View edit(Long id) {
        return View.of("todos.edit").with("todo", Todo.findOrFail(id));
    }

    /** POST /todos */
    public Response store(TodoRequest form) {
        Todo todo = new Todo();
        todo.title = form.title();
        todo.save();
        return Redirect.to("/").with("status", "已添加");
    }

    /** PUT /todos/{id} */
    public Response update(Long id, TodoRequest form) {
        Todo todo = Todo.findOrFail(id);
        todo.title = form.title();
        todo.save();
        return Redirect.to("/").with("status", "已更新");
    }

    /** POST /todos/{id}/toggle */
    public Response toggle(Long id) {
        Todo todo = Todo.findOrFail(id);
        todo.done = !todo.done;
        todo.save();
        return Redirect.to("/").with("status", todo.done ? "已完成" : "已恢复");
    }

    /** POST /todos/{id}/delete */
    public Response destroy(Long id) {
        Todo.findOrFail(id).delete();
        return Redirect.to("/").with("status", "已删除");
    }

    /** GET /api/todos —— 返回 POJO 列表,自动序列化为 JSON */
    public Object apiIndex() {
        return Todo.query().orderByKeyDesc().get().toList();
    }

    /** GET /api/todos/{id} */
    public Object apiShow(Long id) {
        return Todo.findOrFail(id);
    }
}
