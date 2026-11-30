package app.models;

import java.time.Instant;

import net.dobeen.jaravel.auth.AuthModel;
import net.dobeen.jaravel.eloquent.annotations.Fillable;
import net.dobeen.jaravel.eloquent.annotations.HasMany;
import net.dobeen.jaravel.eloquent.annotations.Hidden;
import net.dobeen.jaravel.eloquent.annotations.Id;
import net.dobeen.jaravel.eloquent.annotations.Model;

/**
 * API 用户。密码只用于换取 Token / JWT,**不建立会话**。
 */
@Model
@AuthModel(account = "email")
@Fillable({"name", "email"})
@HasMany(name = "bookmarks", target = Bookmark.class)
public class User extends UserBase {

    @Id public Long id;
    public String name;
    public String email;

    @Hidden public String password;
    @Hidden public String rememberToken;

    public Instant createdAt;
    public Instant updatedAt;
}
