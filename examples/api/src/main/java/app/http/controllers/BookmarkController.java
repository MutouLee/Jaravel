package app.http.controllers;

import java.util.Map;

import org.springframework.stereotype.Component;

import app.http.requests.StoreBookmarkRequest;
import app.http.requests.UpdateBookmarkRequest;
import app.http.resources.BookmarkResource;
import app.models.Bookmark;
import app.models.Bookmark_;
import net.dobeen.jaravel.api.openapi.ApiDoc;
import net.dobeen.jaravel.api.openapi.ApiResponse;
import net.dobeen.jaravel.auth.Auth;
import net.dobeen.jaravel.eloquent.query.Query;
import net.dobeen.jaravel.http.HttpException;
import net.dobeen.jaravel.http.Response;

/**
 * 书签的 JSON CRUD。所有查询都带 {@code user_id},越权得到 404 而不是 403 ——
 * 不暴露「这个 id 存在但不属于你」。
 */
@Component
public class BookmarkController {

    @ApiDoc(summary = "书签列表", tags = "Bookmarks")
    public Object index() {
        return BookmarkResource.collection(owned().paginate(10), BookmarkResource::new);
    }

    @ApiDoc(summary = "单个书签", tags = "Bookmarks")
    public Object show(Long id) {
        return new BookmarkResource(findOwned(id));
    }

    @ApiDoc(summary = "新建书签", tags = "Bookmarks",
            responses = {
                    @ApiResponse(code = 201, description = "创建成功"),
                    @ApiResponse(code = 422, description = "校验失败")
            })
    public Response store(StoreBookmarkRequest form) {
        Bookmark bookmark = create(form);
        return Response.json(new BookmarkResource(bookmark)).status(201);
    }

    @ApiDoc(summary = "更新书签", tags = "Bookmarks")
    public Response update(Long id, UpdateBookmarkRequest form) {
        Bookmark bookmark = findOwned(id);
        form.applyTo(bookmark);
        bookmark.save();
        return Response.json(new BookmarkResource(bookmark));
    }

    @ApiDoc(summary = "删除书签", tags = "Bookmarks",
            responses = @ApiResponse(code = 204, description = "已删除"))
    public Response destroy(Long id) {
        findOwned(id).delete();
        return Response.noContent();
    }

    /**
     * 幂等创建。客户端带 {@code Idempotency-Key};同一个 key + 同一个请求体
     * 重放时返回第一次的响应,不会多插入一行。
     */
    @ApiDoc(summary = "幂等创建书签", tags = "Bookmarks",
            description = "需要 Idempotency-Key 头。",
            responses = {
                    @ApiResponse(code = 201, description = "创建成功"),
                    @ApiResponse(code = 409, description = "同一个 key 的请求体不同")
            })
    public Response duplicate(StoreBookmarkRequest form) {
        return Response.json(new BookmarkResource(create(form))).status(201);
    }

    @ApiDoc(summary = "内容协商", tags = "Bookmarks",
            description = "同一个 URL 按 Accept 返回 JSON / XML / CSV。")
    public Object formats() {
        return Response.negotiated(owned().get().toList())
                .json()
                .xml()
                .csv(c -> c.headers("id", "title", "url", "tags"));
    }

    /** 限流演示:两次通过,第三次 429。 */
    @ApiDoc(summary = "限流演示", tags = "Demo", responses = {
            @ApiResponse(code = 200, description = "通过"),
            @ApiResponse(code = 429, description = "超过 2 次/分钟")
    })
    public Object ping() {
        return Map.of("pong", true);
    }

    private Bookmark create(StoreBookmarkRequest form) {
        Bookmark bookmark = new Bookmark();
        // 归属只能从认证身份写,不能来自请求体
        bookmark.userId = currentUserId();
        bookmark.url = form.url();
        bookmark.title = form.title();
        bookmark.notes = form.notes();
        bookmark.tags = form.tags();
        bookmark.save();
        return bookmark;
    }

    private Query<Bookmark> owned() {
        return Bookmark.query()
                .where(Bookmark_.userId, currentUserId())
                .orderByKeyDesc();
    }

    private Bookmark findOwned(Long id) {
        return Bookmark.query()
                .where(Bookmark_.userId, currentUserId())
                .whereKey(id)
                .firstOrFail();
    }

    private long currentUserId() {
        Object id = Auth.id().orElseThrow(() -> new HttpException(401));
        return ((Number) id).longValue();
    }
}
