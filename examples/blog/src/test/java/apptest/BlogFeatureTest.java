package apptest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import app.models.Author;
import app.models.Comment;
import app.models.Comment_;
import app.models.Post;
import app.models.Post_;
import database.seeders.BlogSeeder;
import net.dobeen.jaravel.testing.FeatureTest;

/**
 * 补齐最初由外部 verify-blog.py 覆盖、但仓库内一直没有测试的写路径:
 * 发帖、评论、软删除/恢复、搜索与 API 信封。
 */
class BlogFeatureTest extends FeatureTest {

    @Test
    @DisplayName("发帖:走 web 组、表单校验后重定向到文章页")
    void storesPost() {
        Author author = Author.factory().createOne();

        post("/posts", Map.of(
                "title", "新文章",
                "body", "这是一篇足够长的正文内容,用来满足最小长度。",
                "author_id", author.id,
                "published", "1"))
                .assertStatus(302);

        Post saved = Post.query().where(Post_.title, "新文章").firstOrFail();
        assertThat(saved.published).isTrue();
    }

    @Test
    @DisplayName("评论:挂到文章下并默认待审核")
    void postsComment() {
        Post post = Post.factory().forAuthor(Author.factory().createOne()).createOne();

        post("/posts/" + post.id + "/comments", Map.of(
                "author_name", "读者",
                "body", "写得好"))
                .assertStatus(302);

        Comment comment = Comment.query().where(Comment_.postId, post.id).firstOrFail();
        assertThat(comment.authorName).isEqualTo("读者");
        assertThat(comment.approved).isFalse();
    }

    @Test
    @DisplayName("软删除与恢复:列表看不到,withTrashed 仍能取回")
    void softDeletesAndRestores() {
        Post post = Post.factory().forAuthor(Author.factory().createOne()).createOne();

        post("/posts/" + post.id + "/delete").assertStatus(302);
        assertThat(Post.query().whereKey(post.id).first()).isEmpty();
        assertThat(Post.withTrashed().whereKey(post.id).firstOrFail().deletedAt).isNotNull();

        post("/posts/" + post.id + "/restore").assertStatus(302);
        assertThat(Post.query().whereKey(post.id).first()).isPresent();
    }

    @Test
    @DisplayName("搜索只返回标题匹配的已发布文章")
    void searchesPublishedPosts() {
        Author author = Author.factory().createOne();

        Post matching = Post.factory().forAuthor(author).createOne();
        matching.title = "GraalVM 入门";
        matching.slug = "graalvm-intro";
        matching.published = true;
        matching.save();

        Post unrelated = Post.factory().forAuthor(author).createOne();
        unrelated.title = "无关文章";
        unrelated.slug = "unrelated";
        unrelated.published = true;
        unrelated.save();

        get("/?q=GraalVM").assertOk()
                .assertSee("GraalVM 入门")
                .assertDontSee("无关文章");
    }

    @Test
    @DisplayName("GET /api/posts 也使用 data 信封")
    void apiIndexUsesDataEnvelope() {
        getJson("/api/posts")
                .assertOk()
                .assertJsonStructure("data.0", java.util.List.of("id", "title", "slug"));
    }

    @Test
    @DisplayName("Seeder 幂等:已存在文章时再次运行不新增")
    void seederIsIdempotent() {
        long before = Post.query().count();

        new BlogSeeder().run();
        new BlogSeeder().run();

        assertThat(Post.query().count()).isEqualTo(before);
    }
}
