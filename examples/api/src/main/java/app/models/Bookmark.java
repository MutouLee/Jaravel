package app.models;

import java.time.Instant;

import net.dobeen.jaravel.eloquent.annotations.BelongsTo;
import net.dobeen.jaravel.eloquent.annotations.Fillable;
import net.dobeen.jaravel.eloquent.annotations.Id;
import net.dobeen.jaravel.eloquent.annotations.Model;

/**
 * 一条书签。用户列不参与 {@code @Fillable} —— 归属只能由服务端从
 * 认证身份写入,不能来自请求体。
 */
@Model
@Fillable({"url", "title", "notes", "tags"})
@BelongsTo(name = "user", target = User.class)
public class Bookmark extends BookmarkBase {

    @Id public Long id;
    public Long userId;
    public String url;
    public String title;
    public String notes;
    public String tags;

    public Instant createdAt;
    public Instant updatedAt;
}
