package database.seeders;

import app.models.Note;
import app.models.Note_;
import app.models.User;
import app.models.User_;
import net.dobeen.jaravel.auth.hash.Hash;
import net.dobeen.jaravel.migration.Seeder;
import net.dobeen.jaravel.permissions.Permissions;

/**
 * 演示账号与 RBAC 数据。
 *
 * <p>此前 {@code /permission-demo/*} 在没有手工造数据时永远 403 ——
 * 示例跑起来根本演示不了 RBAC。这里把管理员角色、权限和笔记一次性种好。
 *
 * <p>账号:{@code admin@example.com} / {@code member@example.com},
 * 密码都是 {@code password123}。
 */
public class DatabaseSeeder implements Seeder {

    public static final String ADMIN_EMAIL = "admin@example.com";
    public static final String MEMBER_EMAIL = "member@example.com";
    public static final String PASSWORD = "password123";

    @Override
    public void run() {
        User admin = user(ADMIN_EMAIL, "管理员");
        user(MEMBER_EMAIL, "普通成员");

        Permissions.createRole("admin", "publish-posts");
        Permissions.assignRole(admin, "admin");

        if (Note.query().where(Note_.userId, admin.id).count() == 0) {
            note(admin, "管理员笔记", "这条笔记用来演示 Policy:只有本人能改。");
            note(admin, "第二条笔记", "RBAC 与 Policy 可以同时工作。");
        }
    }

    private User user(String email, String name) {
        User existing = User.query().where(User_.email, email).first().orElse(null);
        if (existing != null) return existing;

        User user = new User();
        user.name = name;
        user.email = email;
        user.password = Hash.make(PASSWORD);
        user.save();
        return user;
    }

    private void note(User owner, String title, String body) {
        Note note = new Note();
        note.userId = owner.id;
        note.title = title;
        note.body = body;
        note.save();
    }
}
