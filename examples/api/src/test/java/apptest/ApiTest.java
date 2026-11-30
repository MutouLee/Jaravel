package apptest;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import app.models.Bookmark;
import app.models.Bookmark_;
import app.models.User;
import app.models.User_;
import database.seeders.DatabaseSeeder;
import net.dobeen.jaravel.auth.hash.Hash;
import net.dobeen.jaravel.console.Artisan;
import net.dobeen.jaravel.testing.FeatureTest;

/**
 * 书签 API 的端到端验收:两种 guard、资源、分页、问题响应、OpenAPI、
 * 幂等与限流。
 */
class ApiTest extends FeatureTest {

    private static final String PASSWORD = "password123";

    /**
     * 每个测试用独立邮箱。
     *
     * <p>{@code @BeforeEach} 在 RollbackExtension 的事务**之外**执行,
     * 用一个固定邮箱会在第二个测试里撞唯一索引。
     */
    private String email;

    private User user;

    @BeforeEach
    void createUser() {
        email = "demo-" + UUID.randomUUID() + "@test.local";
        user = user(email);
    }

    private User user(String email) {
        User created = new User();
        created.name = "Demo";
        created.email = email;
        created.password = Hash.make(PASSWORD);
        created.save();
        return created;
    }

    private String token() {
        return token(email);
    }

    private String token(String email) {
        return postJson("/api/auth/token", Map.of("email", email, "password", PASSWORD))
                .assertOk()
                .json().get("token").asText();
    }

    private Bookmark bookmark(String title) {
        Bookmark bookmark = new Bookmark();
        bookmark.userId = user.id;
        bookmark.url = "https://example.com/" + title;
        bookmark.title = title;
        bookmark.notes = "note";
        bookmark.tags = "test";
        bookmark.save();
        return bookmark;
    }

    // ================= 认证 =================

    @Test
    @DisplayName("token 认证:换 token 后可以访问 /api/me")
    void tokenGuard() {
        withToken(token()).getJson("/api/me")
                .assertOk()
                .assertJsonPath("email", email)
                .assertJsonPath("guard", "token");
    }

    @Test
    @DisplayName("JWT 认证:签发的 token 可以访问 auth:jwt 路由")
    void jwtGuard() {
        String jwt = postJson("/api/auth/jwt", Map.of("email", email, "password", PASSWORD))
                .assertOk()
                .json().get("token").asText();

        withToken(jwt).getJson("/api/me/jwt")
                .assertOk()
                .assertJsonPath("email", email)
                .assertJsonPath("guard", "jwt");
    }

    @Test
    @DisplayName("没有 token 时返回 401")
    void requiresToken() {
        getJson("/api/bookmarks").assertUnauthorized();
    }

    // ================= CRUD =================

    @Test
    @DisplayName("创建、读取、更新、删除")
    void crud() {
        String token = token();

        long id = withToken(token)
                .postJson("/api/bookmarks", Map.of(
                        "url", "https://example.com",
                        "title", "示例",
                        "notes", "备注",
                        "tags", "demo"))
                .assertCreated()
                .assertJsonPath("data.title", "示例")
                .json().at("/data/id").asLong();

        withToken(token).getJson("/api/bookmarks/" + id)
                .assertOk()
                .assertJsonPath("data.title", "示例");

        withToken(token)
                .putJson("/api/bookmarks/" + id, Map.of("title", "更新后的标题"))
                .assertOk()
                .assertJsonPath("data.title", "更新后的标题");

        withToken(token).deleteJson("/api/bookmarks/" + id).assertNoContent();
        assertThat(Bookmark.query().count()).isZero();
    }

    @Test
    @DisplayName("越权访问别人的书签得到 404,而不是 403")
    void crossUserIsolation() {
        Bookmark mine = bookmark("mine");
        String other = "other-" + UUID.randomUUID() + "@test.local";
        user(other);
        String otherToken = token(other);

        withToken(otherToken).getJson("/api/bookmarks/" + mine.id).assertNotFound();
        withToken(otherToken).getJson("/api/bookmarks")
                .assertOk()
                .assertJsonPath("meta.total", 0);
    }

    // ================= 错误格式 =================

    @Test
    @DisplayName("校验失败返回 422 与字段错误")
    void validationErrors() {
        withToken(token()).postJson("/api/bookmarks", Map.of("title", ""))
                .assertStatus(422)
                .assertJsonPath("errors.title.0", "标题 不能为空。");
    }

    @Test
    @DisplayName("404 也是 problem+json")
    void notFoundIsProblemJson() {
        var response = withToken(token()).getJson("/api/bookmarks/999999");

        response.assertNotFound();
        assertThat(response.header("Content-Type").orElse(""))
                .contains("application/problem+json");
        assertThat(response.json().get("status").asInt()).isEqualTo(404);
    }

    // ================= 分页 / 协商 =================

    @Test
    @DisplayName("分页返回 data / links / meta")
    void pagination() {
        for (int i = 0; i < 12; i++) bookmark("b" + i);

        String token = token();
        withToken(token).getJson("/api/bookmarks")
                .assertOk()
                .assertJsonPath("meta.current_page", 1)
                .assertJsonPath("meta.per_page", 10)
                .assertJsonPath("meta.total", 12);

        var page2 = withToken(token).getJson("/api/bookmarks?page=2").assertOk().json();
        assertThat(page2.get("data").size()).isEqualTo(2);
    }

    @Test
    @DisplayName("同一 URL 按 Accept 返回 XML / CSV")
    void contentNegotiation() {
        bookmark("formats");
        String token = token();

        var xml = withToken(token).withHeader("Accept", "application/xml")
                .get("/api/bookmarks/formats").assertOk();
        assertThat(xml.header("Content-Type").orElse("")).contains("xml");
        assertThat(xml.content()).contains("formats");

        var csv = withToken(token).withHeader("Accept", "text/csv")
                .get("/api/bookmarks/formats").assertOk();
        assertThat(csv.header("Content-Type").orElse("")).contains("csv");
        assertThat(csv.content()).contains("id,title,url,tags").contains("formats");
    }

    // ================= 幂等 / 限流 =================

    @Test
    @DisplayName("同一个 Idempotency-Key 重放不会多插入一行")
    void idempotentCreate() {
        String token = token();
        Map<String, Object> body = Map.of("url", "https://example.com/once", "title", "只此一次");

        var first = withToken(token).withHeader("Idempotency-Key", "demo-key")
                .postJson("/api/bookmarks/idempotent", body)
                .assertCreated();
        var second = withToken(token).withHeader("Idempotency-Key", "demo-key")
                .postJson("/api/bookmarks/idempotent", body)
                .assertCreated();

        assertThat(second.json().at("/data/id").asLong())
                .isEqualTo(first.json().at("/data/id").asLong());
        assertThat(Bookmark.query().count()).isEqualTo(1);
    }

    @Test
    @DisplayName("限流:第 3 次请求 429")
    void rateLimit() {
        getJson("/api/ping").assertOk();
        getJson("/api/ping").assertOk();
        getJson("/api/ping").assertStatus(429);
    }

    // ================= OpenAPI =================

    @Test
    @DisplayName("openapi:generate 输出的路径与 @ApiDoc 摘要")
    void openApi() throws Exception {
        assertThat(Artisan.call("openapi:generate", "--output=target/openapi-test.json")).isZero();

        var document = new ObjectMapper().readTree(
                Files.readString(Path.of("target/openapi-test.json")));
        assertThat(document.at("/paths").has("/api/bookmarks")).isTrue();
        assertThat(document.at("/paths/~1api~1bookmarks/post/summary").asText())
                .isEqualTo("新建书签");
    }

    // ================= 种子 =================

    @Test
    @DisplayName("Seeder 幂等:运行两次仍然只有一个演示用户")
    void seederIsIdempotent() {
        new DatabaseSeeder().run();
        new DatabaseSeeder().run();

        User demo = User.query().where(User_.email, DatabaseSeeder.DEMO_EMAIL).firstOrFail();
        assertThat(User.query().where(User_.email, DatabaseSeeder.DEMO_EMAIL).count()).isEqualTo(1);
        assertThat(Bookmark.query().where(Bookmark_.userId, demo.id).count()).isEqualTo(3);
    }
}
